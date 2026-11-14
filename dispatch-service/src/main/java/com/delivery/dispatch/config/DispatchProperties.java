package com.delivery.dispatch.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 派单配置，对应 application.yml 的 delivery.dispatch.*（接口文档 5.0"配置"）
 * <p>
 * <b>动态刷新</b>：radiusRounds、maxRounds、notifyLimit 放在 Nacos 的 dispatch-service.yaml（原件 nacos-config/），
 * 改完不用重启。roundTimeoutSeconds 不行（见字段注释）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "delivery.dispatch")
public class DispatchProperties {

    /** 每轮等多久没人抢就进入下一轮（秒）。实际生效的是 DispatchMqConfig 里 dispatch.delay.queue 的 TTL，启动时定死，不能放 Nacos 热改 */
    private long roundTimeoutSeconds = 120;

    /** 第 1、2 轮的搜索半径（米），最后一个就是最大半径。yml 里写成 3000,5000，Spring 会自动转成 List */
    private List<Integer> radiusRounds = new ArrayList<>(List.of(3000, 5000));

    /** 最多派几轮 */
    private int maxRounds = 10;

    /** 每轮最多推送给几个骑手 */
    private int notifyLimit = 10;

    /** 第 round 轮（从 1 开始）的搜索半径：超过配置的轮数后一直用最后一个 */
    public int radiusOfRound(int round) {
        int index = Math.min(round, radiusRounds.size()) - 1;
        return radiusRounds.get(Math.max(index, 0));
    }
}
