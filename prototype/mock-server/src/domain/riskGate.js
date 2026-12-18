import { ApiError, STATUS, ERROR_CODES } from '../errors.js'

/**
 * RiskGate 只做一件事：含 HIGH 品类时必须存在 RiskAcknowledgement。
 * 居民交接确认由 CollectApp 编排检查，不在这里重复。
 */
export const riskGate = {
  assertRiskAcked(order) {
    const hasHighRisk = order.items.some((item) => item.category?.riskLevel === 'HIGH')
    if (hasHighRisk && !order.riskAck) {
      throw new ApiError(
        STATUS.CONFLICT,
        ERROR_CODES.RISK_GATE_BLOCKED,
        '订单包含高风险含数据设备，居民完成风险知情确认前禁止揽收',
        { orderId: order.id },
      )
    }
  },
}
