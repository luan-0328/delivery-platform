package com.delivery.rider.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.delivery.api.rider.dto.NearbyRiderDTO;
import com.delivery.api.rider.dto.RiderBriefDTO;
import com.delivery.api.rider.enums.RiderErrorCode;
import com.delivery.common.core.enums.CodeEnum;
import com.delivery.common.core.enums.RiderWorkStatus;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.redis.constant.RedisKeys;
import com.delivery.rider.dto.LocationReq;
import com.delivery.rider.dto.RiderReq;
import com.delivery.rider.entity.Rider;
import com.delivery.rider.mapper.RiderMapper;
import com.delivery.rider.service.RiderService;
import com.delivery.rider.vo.RiderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 骑手档案、上下线、位置上报（接口文档 4.0 ~ 4.5）
 * <p>
 * 两条规则：
 * <ul>
 *     <li>异常一律 {@code new BizException(RiderErrorCode.XXX)}，不要用 RuntimeException（会变成 500，前端拿不到错误码）；</li>
 *     <li>Redis key 一律用 {@link RedisKeys}，不要自己拼。</li>
 * </ul>
 * Redis 用 StringRedisTemplate：GEO 的 member（riderId）和心跳 key 的值（时间戳）都是字符串，不需要 JSON。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RiderServiceImpl extends ServiceImpl<RiderMapper, Rider> implements RiderService {

    /** 6.4.1 附近骑手：limit 不传时取 10，最多 50 */
    private static final int DEFAULT_NEARBY_LIMIT = 10;
    private static final int MAX_NEARBY_LIMIT = 50;

    private final StringRedisTemplate stringRedisTemplate;

    // ======================== 4.1 创建档案 ========================

    @Override
    public Long create(Long userId, RiderReq req) {
        // 一个骑手账号只能有一个档案
        if (lambdaQuery().eq(Rider::getUserId, userId).exists()) {
            throw new BizException(RiderErrorCode.RIDER_EXISTS);
        }

        Rider rider = new Rider();
        rider.setUserId(userId);
        rider.setRealName(req.getRealName());
        rider.setPhone(req.getPhone());
        // 新档案默认离线，骑手自己调 4.3 上线
        rider.setWorkStatus(RiderWorkStatus.OFFLINE.getCode());

        // 并发重复提交时，上面的查询可能都查不到，靠唯一索引 uk_user 兜底
        try {
            save(rider);
        } catch (DuplicateKeyException e) {
            throw new BizException(RiderErrorCode.RIDER_EXISTS);
        }
        return rider.getId();
    }

    // ======================== 4.2 我的档案 ========================

    /**
     * 不管在线还是离线都返回档案；"没有位置""心跳已过期"是正常情况，对应字段为 null。
     */
    @Override
    public RiderVO getMine(Long userId) {
        Rider rider = getByUserIdOrThrow(userId);

        RiderVO vo = new RiderVO();
        vo.setId(rider.getId());
        vo.setRealName(rider.getRealName());
        vo.setPhone(rider.getPhone());
        vo.setWorkStatus(rider.getWorkStatus());
        vo.setWorkStatusDesc(CodeEnum.descOf(RiderWorkStatus.class, rider.getWorkStatus()));

        // 位置：上线（4.3）或上报（4.5）后才在 GEO 里。
        // 注意 position() 查不到时返回的列表不是 null，而是列表里的元素是 null，两层都要判断
        List<Point> points = stringRedisTemplate.opsForGeo()
                .position(RedisKeys.RIDER_GEO, rider.getId().toString());
        Point point = (points == null || points.isEmpty()) ? null : points.get(0);
        if (point != null) {
            // Point 的 x 是经度、y 是纬度；GEO 存的是 double，转回 BigDecimal 保留 6 位
            vo.setLng(BigDecimal.valueOf(point.getX()).setScale(6, RoundingMode.HALF_UP));
            vo.setLat(BigDecimal.valueOf(point.getY()).setScale(6, RoundingMode.HALF_UP));
        }

        // 最近上报时间：心跳 key 的值是毫秒时间戳；超过 60 秒没上报，key 过期了就是 null
        String millis = stringRedisTemplate.opsForValue().get(RedisKeys.riderActive(rider.getId()));
        if (millis != null) {
            vo.setLastReportTime(LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(Long.parseLong(millis)), ZoneId.systemDefault()));
        }
        return vo;
    }

    // ======================== 4.3 ~ 4.5 上下线、位置 ========================

    @Override
    public void online(Long userId, LocationReq req) {
        Rider rider = getByUserIdOrThrow(userId);

        // 1. 先改库：条件更新 0 → 1。返回 false 说明已经在线（重复点上线、重新打开 App），不报错，继续刷新位置
        lambdaUpdate()
                .set(Rider::getWorkStatus, RiderWorkStatus.ONLINE.getCode())
                .eq(Rider::getId, rider.getId())
                .eq(Rider::getWorkStatus, RiderWorkStatus.OFFLINE.getCode())
                .update();

        // 2. 再写 Redis：改库成功、写 Redis 失败时，骑手只是暂时派不到单，下一次心跳就补上了
        refreshLocation(rider.getId(), req);
    }

    @Override
    public void offline(Long userId) {
        Rider rider = getByUserIdOrThrow(userId);

        // 1. 条件更新 1 → 0。返回 false 说明已经离线，不报错（重复下线返回成功）
        lambdaUpdate()
                .set(Rider::getWorkStatus, RiderWorkStatus.OFFLINE.getCode())
                .eq(Rider::getId, rider.getId())
                .eq(Rider::getWorkStatus, RiderWorkStatus.ONLINE.getCode())
                .update();

        // 2. 从 GEO 里删掉（不再出现在附近骑手里），删掉心跳 key。
        //    不能用 decrement：心跳 key 过期后再 DECR 会新建一个值为 -1、永不过期的 key，骑手就永远"有心跳"了
        stringRedisTemplate.opsForGeo().remove(RedisKeys.RIDER_GEO, rider.getId().toString());
        stringRedisTemplate.delete(RedisKeys.riderActive(rider.getId()));
    }

    /**
     * 只写 Redis、不写库：每个骑手每分钟 4 次，位置只需要最新的。
     * 这里查一次库是为了拿 riderId 和状态，走 uk_user 唯一索引，代价很小。
     */
    @Override
    public void reportLocation(Long userId, LocationReq req) {
        Rider rider = getByUserIdOrThrow(userId);
        if (RiderWorkStatus.OFFLINE.getCode().equals(rider.getWorkStatus())) {
            throw new BizException(RiderErrorCode.RIDER_OFFLINE);
        }
        refreshLocation(rider.getId(), req);
    }

    /** 4.3、4.5 共用：GEOADD 覆盖位置 + 心跳 key 重新计时 60 秒（值是当前毫秒，4.2 用它显示最近上报时间） */
    private void refreshLocation(Long riderId, LocationReq req) {
        stringRedisTemplate.opsForGeo().add(RedisKeys.RIDER_GEO,
                new Point(req.getLng().doubleValue(), req.getLat().doubleValue()),   // x 经度、y 纬度
                riderId.toString());
        stringRedisTemplate.opsForValue().set(RedisKeys.riderActive(riderId),
                String.valueOf(System.currentTimeMillis()),
                Duration.ofSeconds(RedisKeys.RIDER_ACTIVE_TTL_SECONDS));
    }

    // ======================== 6.4 内部接口 ========================

    /**
     * 6.4.1 附近在线骑手（dispatch 派单用）。思路是"由少到多地过滤"，每一步只处理上一步剩下的：
     * <pre>
     * ① GEO 搜索：只找半径内的骑手，多取一些（limit × 2），因为后面还要过滤
     * ② multiGet 一次查完这些骑手的心跳 key：去掉 60 秒没上报的（App 崩了、断网了）
     * ③ listByIds 一次查完剩下骑手的档案：去掉离线的（work_status != 1）
     * ④ 保持 ① 的距离顺序，取前 limit 个
     * </pre>
     * 不能反过来"先找心跳还在的骑手"：心跳 key 按 riderId 分开存，不知道 riderId 就只能 KEYS 扫全库，会卡住 Redis。
     * <p>
     * ②③ 都是<b>批量</b>查询：N 个候选骑手只查 1 次 Redis + 1 次数据库，不要在循环里一个个查（N+1 问题）。
     */
    @Override
    public List<NearbyRiderDTO> nearby(BigDecimal lng, BigDecimal lat, Integer radius, Integer limit) {
        if (radius == null || radius <= 0) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "搜索半径必须大于 0");
        }
        // limit 可以不传（RiderClient 上是 required = false）：不传取 10，最多 50
        int size = limit == null ? DEFAULT_NEARBY_LIMIT : Math.min(Math.max(limit, 1), MAX_NEARBY_LIMIT);

        // ① GEO 搜索。对应 GEOSEARCH rider:geo FROMLONLAT lng lat BYRADIUS radius m ASC COUNT size*2 WITHDIST
        //   需要 Redis 6.2+；单位显式写成米，返回的距离也是米
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo().search(
                RedisKeys.RIDER_GEO,
                GeoReference.fromCoordinate(lng.doubleValue(), lat.doubleValue()),
                new Distance(radius, RedisGeoCommands.DistanceUnit.METERS),
                RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs()
                        .includeDistance()          // 结果里带上距离
                        .sortAscending()            // 由近到远
                        .limit(size * 2L));         // 多取一倍，给后面的过滤留余量
        if (results == null || results.getContent().isEmpty()) {
            return new ArrayList<>();
        }
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> candidates = results.getContent();

        // ② 心跳：一次 MGET 查完。返回的列表和传进去的 key 一一对应，值为 null 说明心跳已过期
        List<String> activeKeys = new ArrayList<>(candidates.size());
        for (GeoResult<RedisGeoCommands.GeoLocation<String>> candidate : candidates) {
            activeKeys.add(RedisKeys.riderActive(Long.valueOf(candidate.getContent().getName())));
        }
        List<String> heartbeats = stringRedisTemplate.opsForValue().multiGet(activeKeys);

        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> alive = new ArrayList<>();
        List<Long> aliveIds = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            if (heartbeats != null && heartbeats.get(i) != null) {
                alive.add(candidates.get(i));
                aliveIds.add(Long.valueOf(candidates.get(i).getContent().getName()));
            }
        }
        if (aliveIds.isEmpty()) {
            // 不能拿空集合去 listByIds：会拼出 IN ()，SQL 不合法
            return new ArrayList<>();
        }

        // ③ 在线状态：一次 IN 查询，只留 work_status = 1 的
        Set<Long> onlineIds = new HashSet<>();
        for (Rider rider : listByIds(aliveIds)) {
            if (RiderWorkStatus.ONLINE.getCode().equals(rider.getWorkStatus())) {
                onlineIds.add(rider.getId());
            }
        }

        // ④ 按 ① 的顺序（由近到远）遍历，凑够 size 个就停
        List<NearbyRiderDTO> nearby = new ArrayList<>(size);
        for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : alive) {
            Long riderId = Long.valueOf(result.getContent().getName());
            if (!onlineIds.contains(riderId)) {
                continue;
            }
            NearbyRiderDTO dto = new NearbyRiderDTO();
            dto.setRiderId(riderId);
            // 距离是 double（米），四舍五入成整数
            dto.setDistance((int) Math.round(result.getDistance().getValue()));
            nearby.add(dto);
            if (nearby.size() >= size) {
                break;
            }
        }
        return nearby;
    }

    /** 6.4.2：按骑手档案主键查（riderId 就是 t_rider.id，所以这里用 getById 是对的） */
    @Override
    public Integer getWorkStatus(Long riderId) {
        Rider rider = getById(riderId);
        if (rider == null) {
            throw new BizException(RiderErrorCode.RIDER_NOT_FOUND);
        }
        return rider.getWorkStatus();
    }

    /**
     * 6.4.3：传进来的是<b>账号 id（t_user.id）</b>，不是 t_rider 的主键，所以不能用 getById，
     * 要按 user_id 列查——直接复用 getByUserIdOrThrow。
     */
    @Override
    public RiderBriefDTO getBriefByUserId(Long userId) {
        Rider rider = getByUserIdOrThrow(userId);
        // DTO 叫 riderId、实体叫 id，BeanUtils 拷不过去，手动 set
        RiderBriefDTO dto = new RiderBriefDTO();
        dto.setRiderId(rider.getId());
        dto.setUserId(rider.getUserId());
        dto.setRealName(rider.getRealName());
        dto.setPhone(rider.getPhone());
        dto.setWorkStatus(rider.getWorkStatus());
        return dto;
    }

    // ======================== 公共方法 ========================

    @Override
    public Rider getByUserIdOrThrow(Long userId) {
        Rider rider = lambdaQuery().eq(Rider::getUserId, userId).one();
        if (rider == null) {
            throw new BizException(RiderErrorCode.RIDER_NOT_FOUND);
        }
        return rider;
    }
}
