export class ApiError extends Error {
  constructor(status, code, message, extra = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.extra = extra
  }
}

export const STATUS = {
  BAD_REQUEST: 400,
  FORBIDDEN: 403,
  NOT_FOUND: 404,
  CONFLICT: 409,
}

export const ERROR_CODES = {
  OUT_OF_ZONE: 'OUT_OF_ZONE',
  SLOT_FULL: 'SLOT_FULL',
  FORBIDDEN_CATEGORY: 'FORBIDDEN_CATEGORY',
  ILLEGAL_TRANSITION: 'ILLEGAL_TRANSITION',
  RISK_GATE_BLOCKED: 'RISK_GATE_BLOCKED',
  NEED_RESIDENT_CONFIRM: 'NEED_RESIDENT_CONFIRM',
  FORBIDDEN: 'FORBIDDEN',
  NOT_FOUND: 'NOT_FOUND',
  VALIDATION_ERROR: 'VALIDATION_ERROR',
}

export function validationError(message) {
  return new ApiError(STATUS.BAD_REQUEST, ERROR_CODES.VALIDATION_ERROR, message)
}
