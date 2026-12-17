package com.etrace.domain.port;

import com.etrace.domain.model.CustodyEventDraft;

import java.util.List;

/**
 * 只追加监管链账本端口（亮点①核心，BR-05 / INV-4）。
 * 严禁提供 update 或 delete 方法，确保审计链不可篡改。
 */
public interface CustodyLedger {

    CustodyEventDraft append(CustodyEventDraft draft);

    List<CustodyEventDraft> listByOrder(String orderId);
}
