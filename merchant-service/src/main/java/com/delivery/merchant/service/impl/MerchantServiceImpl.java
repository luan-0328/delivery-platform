package com.delivery.merchant.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.delivery.api.merchant.dto.MerchantBriefDTO;
import com.delivery.api.merchant.enums.MerchantErrorCode;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.result.PageResult;
import com.delivery.common.redis.constant.RedisKeys;
import com.delivery.merchant.dto.MerchantQueryReq;
import com.delivery.merchant.dto.MerchantReq;
import com.delivery.merchant.entity.Merchant;
import com.delivery.merchant.mapper.MerchantMapper;
import com.delivery.merchant.service.MerchantService;
import com.delivery.merchant.vo.MerchantVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class MerchantServiceImpl extends ServiceImpl<MerchantMapper, Merchant> implements MerchantService {

    /** 营业状态 */
    private static final int STATUS_CLOSED = 0;
    private static final int STATUS_OPEN = 1;

    /** 没抢到重建锁时的重试次数和间隔 */
    private static final int REBUILD_RETRY_TIMES = 3;
    private static final long REBUILD_RETRY_INTERVAL_MS = 50;
    /** 重建锁租期：查库 + 写缓存远用不了 10 秒，到期自动释放，防止服务宕机后锁一直不放 */
    private static final long REBUILD_LOCK_LEASE_SECONDS = 10;
    /** 随机 TTL 上限，防止大量缓存同一时刻过期（雪崩） */
    private static final long TTL_RANDOM_SECONDS = 300;

    /** common-redis 提供的 RedisTemplate<String, Object>，value 是 JSON，已支持 LocalTime */
    private final RedisTemplate<String, Object> redisTemplate;
    private final RedissonClient redissonClient;

    // ======================== 2.1 ~ 2.4 商户自己的档案 ========================

    @Override
    public Long create(Long userId, MerchantReq req) {
        // 1. 一个商户账号只能有一个档案
        if (lambdaQuery().eq(Merchant::getUserId, userId).exists()) {
            throw new BizException(MerchantErrorCode.MERCHANT_EXISTS);
        }

        // 2. 组装实体：user_id 来自登录态，不来自请求体；新店默认打烊，商户自己调 2.4 开店
        Merchant merchant = new Merchant();
        fillProfile(merchant, req);
        merchant.setUserId(userId);
        merchant.setBusinessStatus(STATUS_CLOSED);

        // 3. 并发重复提交时，第 1 步的查询可能都查不到，靠唯一索引 uk_user 兜底
        try {
            save(merchant);
        } catch (DuplicateKeyException e) {
            throw new BizException(MerchantErrorCode.MERCHANT_EXISTS);
        }
        // 新档案不写缓存：缓存只在第一次被查询时（2.6）才建立
        return merchant.getId();
    }

    @Override
    public MerchantVO getMine(Long userId) {
        return toVO(getByUserIdOrThrow(userId));
    }

    @Override
    public void updateMine(Long userId, MerchantReq req) {
        Merchant current = getByUserIdOrThrow(userId);

        // 只放 id 和要改的字段：updateById 跳过 null，所以 business_status、user_id 不会被动到
        Merchant update = new Merchant();
        update.setId(current.getId());
        fillProfile(update, req);
        updateById(update);

        // 先改库，再删缓存（Cache Aside）。不要"改缓存"，下次查询时会自动用新数据重建
        evictCache(current.getId());
    }

    @Override
    public void updateBusinessStatus(Long userId, Integer businessStatus) {
        Merchant current = getByUserIdOrThrow(userId);

        Merchant update = new Merchant();
        update.setId(current.getId());
        update.setBusinessStatus(businessStatus);
        updateById(update);

        evictCache(current.getId());
    }

    @Override
    public Merchant getByUserIdOrThrow(Long userId) {
        Merchant merchant = lambdaQuery().eq(Merchant::getUserId, userId).one();
        if (merchant == null) {
            throw new BizException(MerchantErrorCode.MERCHANT_NOT_FOUND);
        }
        return merchant;
    }

    // ======================== 6.2 内部接口 ========================

    /**
     * 直接查库，不复用 2.6 的缓存：
     * <ul>
     *     <li>MerchantBriefDTO 要返回 userId，缓存的 MerchantVO 里没有；</li>
     *     <li>下单要以最新的营业状态为准；下单的频率远低于浏览，按主键查一次库没有压力。</li>
     * </ul>
     */
    @Override
    public MerchantBriefDTO checkForOrder(Long merchantId) {
        Merchant merchant = getById(merchantId);
        if (merchant == null) {
            throw new BizException(MerchantErrorCode.MERCHANT_NOT_FOUND);
        }
        if (!Integer.valueOf(STATUS_OPEN).equals(merchant.getBusinessStatus())) {
            throw new BizException(MerchantErrorCode.MERCHANT_CLOSED);
        }
        return toBrief(merchant);
    }

    /** 不判断营业状态：打烊之后商户也要能处理已经下了的订单（接单、拒单、查订单） */
    @Override
    public MerchantBriefDTO getBriefByUserId(Long userId) {
        return toBrief(getByUserIdOrThrow(userId));
    }

    // ======================== 2.5 列表 ========================

    @Override
    public PageResult<MerchantVO> list(MerchantQueryReq req) {
        // pageNum / pageSize 的默认值和范围由 PageReq 上的注解保证（Controller 加了 @Valid），这里不用再判断
        String keyword = StringUtils.hasText(req.getKeyword()) ? req.getKeyword().trim() : null;
        // onlyOpen 是 Boolean，不能直接拿去和 Integer 的 business_status 比较：不传按 true
        boolean onlyOpen = !Boolean.FALSE.equals(req.getOnlyOpen());

        Page<Merchant> page = lambdaQuery()
                .like(keyword != null, Merchant::getName, keyword)
                .eq(onlyOpen, Merchant::getBusinessStatus, STATUS_OPEN)
                .orderByDesc(Merchant::getBusinessStatus)
                .orderByDesc(Merchant::getCreateTime)
                .page(new Page<>(req.getPageNum(), req.getPageSize()));

        return PageResult.of(page.getTotal(), page.getRecords().stream().map(this::toVO).toList());
    }

    // ======================== 2.6 详情（Cache Aside） ========================

    @Override
    public MerchantVO getMerchantCached(Long merchantId) {
        String infoKey = RedisKeys.merchantInfo(merchantId);
        String nullKey = RedisKeys.merchantNull(merchantId);

        for (int i = 0; i <= REBUILD_RETRY_TIMES; i++) {
            // 1. 查缓存，命中直接返回（绝大多数请求走到这里就结束了）
            MerchantVO cached = readCache(infoKey);
            if (cached != null) {
                return cached;
            }
            // 2. 空值标记：刚查过库确认不存在，2 分钟内不再查库（防穿透）
            if (Boolean.TRUE.equals(redisTemplate.hasKey(nullKey))) {
                throw new BizException(MerchantErrorCode.MERCHANT_NOT_FOUND);
            }
            // 3. 缓存没有：只让一个线程去查库重建，其余线程稍等再读缓存（防击穿）
            RLock lock = redissonClient.getLock(RedisKeys.merchantRebuildLock(merchantId));
            boolean locked = false;
            try {
                // waitTime = 0：抢不到立刻返回 false，不要在锁上阻塞 Tomcat 线程
                locked = lock.tryLock(0, REBUILD_LOCK_LEASE_SECONDS, TimeUnit.SECONDS);
                if (locked) {
                    return rebuildCache(merchantId, infoKey, nullKey);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } finally {
                // 只有自己拿到的锁才能释放：没拿到锁时调用 unlock 会抛 IllegalMonitorStateException
                if (locked && lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            }
            if (!sleepQuietly(REBUILD_RETRY_INTERVAL_MS)) {
                break;
            }
        }

        // 4. 重试几次还没等到缓存（例如 Redis 很慢），直接查库返回，不写缓存
        log.debug("商户缓存重建等待超时，直接查库 merchantId={}", merchantId);
        Merchant merchant = getById(merchantId);
        if (merchant == null) {
            throw new BizException(MerchantErrorCode.MERCHANT_NOT_FOUND);
        }
        return toVO(merchant);
    }

    /** 拿到锁之后执行：双重检查 → 查库 → 写缓存 / 写空值 */
    private MerchantVO rebuildCache(Long merchantId, String infoKey, String nullKey) {
        // 双重检查：等锁的这段时间里，上一个拿锁的线程可能已经把缓存建好了
        MerchantVO cached = readCache(infoKey);
        if (cached != null) {
            return cached;
        }

        Merchant merchant = getById(merchantId);
        if (merchant == null) {
            redisTemplate.opsForValue().set(nullKey, "1", Duration.ofMinutes(RedisKeys.MERCHANT_NULL_TTL_MINUTES));
            throw new BizException(MerchantErrorCode.MERCHANT_NOT_FOUND);
        }

        MerchantVO vo = toVO(merchant);
        Duration ttl = Duration.ofMinutes(RedisKeys.MERCHANT_INFO_TTL_MINUTES)
                .plusSeconds(ThreadLocalRandom.current().nextLong(TTL_RANDOM_SECONDS + 1));
        redisTemplate.opsForValue().set(infoKey, vo, ttl);
        return vo;
    }

    private MerchantVO readCache(String key) {
        Object value = redisTemplate.opsForValue().get(key);
        return value instanceof MerchantVO vo ? vo : null;
    }

    private void evictCache(Long merchantId) {
        redisTemplate.delete(RedisKeys.merchantInfo(merchantId));
    }

    /** @return false 表示线程被中断，调用方应停止重试 */
    private boolean sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    // ======================== 转换 ========================

    /** 2.1、2.3 共用：只拷贝档案字段，显式 set，比 BeanUtils 更清楚改了哪些列 */
    private void fillProfile(Merchant merchant, MerchantReq req) {
        merchant.setName(req.getName());
        merchant.setPhone(req.getPhone());
        merchant.setAddress(req.getAddress());
        merchant.setLng(req.getLng());
        merchant.setLat(req.getLat());
        merchant.setOpenTime(req.getOpenTime());
        merchant.setCloseTime(req.getCloseTime());
    }

    /** 内部接口的返回值：字段名是 merchantId 不是 id，BeanUtils 拷不过去，手动 set */
    private MerchantBriefDTO toBrief(Merchant merchant) {
        MerchantBriefDTO dto = new MerchantBriefDTO();
        dto.setMerchantId(merchant.getId());
        dto.setUserId(merchant.getUserId());
        dto.setName(merchant.getName());
        dto.setAddress(merchant.getAddress());
        dto.setLng(merchant.getLng());
        dto.setLat(merchant.getLat());
        dto.setBusinessStatus(merchant.getBusinessStatus());
        return dto;
    }

    /** VO 里没有 userId、deleted 等内部字段，只拷贝同名字段 */
    private MerchantVO toVO(Merchant merchant) {
        MerchantVO vo = new MerchantVO();
        vo.setId(merchant.getId());
        vo.setName(merchant.getName());
        vo.setPhone(merchant.getPhone());
        vo.setAddress(merchant.getAddress());
        vo.setLng(merchant.getLng());
        vo.setLat(merchant.getLat());
        vo.setBusinessStatus(merchant.getBusinessStatus());
        vo.setOpenTime(merchant.getOpenTime());
        vo.setCloseTime(merchant.getCloseTime());
        return vo;
    }
}
