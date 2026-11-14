package com.delivery.rider.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.delivery.api.rider.dto.NearbyRiderDTO;
import com.delivery.api.rider.dto.RiderBriefDTO;
import com.delivery.rider.dto.LocationReq;
import com.delivery.rider.dto.RiderReq;
import com.delivery.rider.entity.Rider;
import com.delivery.rider.vo.RiderVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * 骑手（接口文档 4.1 ~ 4.5；内部接口 6.4 你来加）
 * <p>
 * userId 由 Controller 从 UserContext 取出后传进来，和其他服务保持一致。
 */
public interface RiderService extends IService<Rider> {

    /** 4.1 创建骑手档案，返回 riderId */
    Long create(Long userId, RiderReq req);

    /** 4.2 我的骑手档案（含 Redis 里的最新位置和最近上报时间） */
    RiderVO getMine(Long userId);

    /** 4.3 上线 */
    void online(Long userId, LocationReq req);

    /** 4.4 下线 */
    void offline(Long userId);

    /** 4.5 位置上报（心跳） */
    void reportLocation(Long userId, LocationReq req);

    /** 当前账号对应的骑手，没有 → 40001。4.2 ~ 4.5 和内部接口 6.4.3 都用它 */
    Rider getByUserIdOrThrow(Long userId);

    // ---------------- 内部接口（接口文档 6.4），给 dispatch-service、order-service 调用 ----------------

    /** 6.4.1 附近在线骑手，按距离升序；没有骑手返回空列表 */
    List<NearbyRiderDTO> nearby(BigDecimal lng, BigDecimal lat, Integer radius, Integer limit);

    /** 6.4.2 骑手工作状态：0 离线 / 1 在线；不存在 → 40001 */
    Integer getWorkStatus(Long riderId);

    /** 6.4.3 账号查骑手；不存在 → 40001，不判断工作状态 */
    RiderBriefDTO getBriefByUserId(Long userId);
}
