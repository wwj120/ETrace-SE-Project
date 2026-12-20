import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  assignOrder,
  cancelOrder,
  createOrder,
  getOrder,
  markException,
  resolveException,
  updateSlot,
} from '../src/services.js'
import { db, resetDb, slotOccupied } from '../src/store.js'

test('resuming an exception reserves a slot only when capacity is available', () => {
  resetDb()
  const resident = db.users.find((user) => user.role === 'RESIDENT')
  const admin = db.users.find((user) => user.role === 'ADMIN')
  const collector = db.users.find((user) => user.role === 'COLLECTOR')
  const slot = db.slots[0]
  updateSlot(admin, slot.id, { capacity: 1 })
  const payload = {
    zoneId: slot.zoneId,
    slotDate: slot.slotDate,
    slotCode: slot.slotCode,
    addressText: '教学演示地址',
    phone: '13812345678',
    items: [{ categoryId: 'cat-appliance', quantity: 1 }],
  }

  const original = createOrder(resident, payload)
  assignOrder(admin, original.id, { collectorId: collector.id })
  const suspended = markException(admin, original.id, { note: '临时挂起' })
  const replacement = createOrder(resident, payload)
  assert.throws(() => resolveException(admin, original.id, { action: 'RESUME' }), {
    status: 409,
    code: 'SLOT_FULL',
  })
  const blocked = getOrder(admin, original.id)
  assert.equal(blocked.status, 'Exception')
  assert.deepEqual(blocked.events, suspended.events)
  assert.equal(slotOccupied(slot), 1)

  cancelOrder(resident, replacement.id)
  const resumed = resolveException(admin, original.id, { action: 'RESUME' })
  assert.equal(resumed.status, 'Assigned')
  assert.equal(resumed.events.at(-1).eventType, 'EXCEPTION_RESOLVED')
  assert.equal(slotOccupied(slot), 1)
})
