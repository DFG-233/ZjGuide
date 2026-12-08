package com.zjguide.service.ai.llm;

/**
 * 模型调用的传输层抽象。
 *
 * <p>抽成接口的目的：测试时可用假实现返回预设字符串，
 * 避免真的发起网络请求，也避免打桩 HttpClient 这种复杂写法。</p>
 */
public interface LlmTransport {

    /**
     * 发起一次对话补全请求。
     *
     * @return 模型返回的文本内容
     * @throws LlmException 网络错误、超时、非 2xx 响应
     */
    String chat(LlmRequest request) throws LlmException;
}
