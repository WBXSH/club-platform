package com.g01.club.service;

/**
 * 短信发送通道抽象。
 *
 * <p>刻意不绑定任何云厂商 SDK：不同通道对"谁来生成验证码"的支持不一样
 * （有的支持传入自定义验证码，有的只能由通道生成后回传），
 * 所以 {@link #send} 返回"本次实际下发的验证码"，调用方以返回值为准进行存储与比对。
 *
 * <p>已实现：
 * <ul>
 *   <li>{@code g01.sms.provider=log}（默认）：不真实发送，只打印日志，配合
 *       {@code g01.sms.debug=true} 把验证码回传给前端，便于课程演示与联调；</li>
 *   <li>{@code g01.sms.provider=http}：把 {@code {phone, code, ttl, template}} POST 到
 *       {@code g01.sms.http.url}，适配任意个人可用的 HTTP 短信网关（含自建转发服务）；</li>
 *   <li>{@code g01.sms.provider=aliyun-pnvs}：阿里云号码认证服务「短信认证」，
 *       个人实名即可用，无需企业资质与自建签名。</li>
 * </ul>
 */
public interface SmsSender {

    /**
     * @param phone      接收手机号
     * @param code       期望下发的验证码（通道不支持自定义时会忽略，以返回值为准）
     * @param ttlSeconds 有效期（秒），便于短信文案里写"X 分钟内有效"
     * @return 本次实际下发的验证码；调用方用它写入缓存并与用户输入比对。
     *         返回 {@code null}/空白视为「通道未确认下发」，调用方会删除缓存并报错，
     *         实现类不得吞掉异常后返回空值来伪装成功。
     */
    String send(String phone, String code, long ttlSeconds);

    /** 通道名称，写日志用 */
    default String provider() {
        return getClass().getSimpleName();
    }
}
