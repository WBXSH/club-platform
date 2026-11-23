package com.g01.club.service.impl.sms;

import com.g01.club.service.SmsSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 开发/演示用短信通道：不调用任何外部服务，只把验证码打到日志。
 *
 * <p>配合 {@code g01.sms.debug=true}，接口会把验证码回传给前端，
 * 这样没有短信资质也能完整演示「忘记密码 → 短信验证码 → 重置」全流程。
 * 生产环境请把 provider 换成 http（或自研实现），并关闭 debug。
 */
@Component
@ConditionalOnProperty(name = "g01.sms.provider", havingValue = "log", matchIfMissing = true)
public class LogSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LogSmsSender.class);

    @Override
    public String send(String phone, String code, long ttlSeconds) {
        log.info("[SMS-DEV] 向 {} 发送验证码 {}，{} 秒内有效（未接入真实短信通道，仅打印日志）",
                mask(phone), code, ttlSeconds);
        return code;
    }

    @Override
    public String provider() {
        return "log";
    }

    private String mask(String phone) {
        if (phone == null || phone.length() < 11) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}
