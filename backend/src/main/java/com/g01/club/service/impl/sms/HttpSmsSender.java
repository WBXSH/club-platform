package com.g01.club.service.impl.sms;

import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;
import com.g01.club.service.SmsSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 通用 HTTP 短信通道：把验证码 POST 给任意个人可用的短信网关。
 *
 * <p>启用方式（application.yml 或环境变量）：
 * <pre>
 * g01:
 *   sms:
 *     provider: http
 *     http:
 *       url: https://your-gateway/send
 *       token: 可选，放在 Authorization: Bearer 头里
 *       template: 可选，短信模板标识
 * </pre>
 *
 * <p>请求体：{"phone":"138..","code":"123456","ttl":300,"template":"..."}
 * 只要网关返回 2xx 即视为发送成功；非 2xx 或网络异常统一抛业务异常。
 * 这样不绑定任何厂商 SDK，个人开发者用自建转发或小厂商通道都能接。
 */
@Component
@ConditionalOnProperty(name = "g01.sms.provider", havingValue = "http")
public class HttpSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(HttpSmsSender.class);

    private final RestClient restClient = RestClient.create();

    @Value("${g01.sms.http.url:}")
    private String url;

    @Value("${g01.sms.http.token:}")
    private String token;

    @Value("${g01.sms.http.template:}")
    private String template;

    @Override
    public String send(String phone, String code, long ttlSeconds) {
        if (url == null || url.isBlank()) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "短信通道未配置（g01.sms.http.url 为空）");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("phone", phone);
        payload.put("code", code);
        payload.put("ttl", ttlSeconds);
        payload.put("template", template);
        try {
            restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (token != null && !token.isBlank()) {
                            headers.setBearerAuth(token);
                        }
                    })
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
            log.info("短信已通过 HTTP 网关发送 phone={}", mask(phone));
            return code;
        } catch (RestClientException ex) {
            log.error("短信发送失败 url={} phone={}", url, mask(phone), ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "短信发送失败，请稍后重试");
        }
    }

    @Override
    public String provider() {
        return "http";
    }

    private String mask(String phone) {
        if (phone == null || phone.length() < 11) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}
