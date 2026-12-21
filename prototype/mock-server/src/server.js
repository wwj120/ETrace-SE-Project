import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import express from 'express'
import { ApiError } from './errors.js'
import { findUserByToken, resetDb } from './store.js'
import * as services from './services.js'

const __filename = fileURLToPath(import.meta.url)
const __dirname = path.dirname(__filename)
const frontendDist = path.resolve(__dirname, '../../frontend/dist')
const PORT = Number(process.env.PORT || 8080)

resetDb()

const app = express()

app.disable('x-powered-by')
app.use(express.json({ limit: '1mb' }))
app.use((req, res, next) => {
  if (req.headers.origin) {
    res.setHeader('Access-Control-Allow-Origin', req.headers.origin)
    res.setHeader('Vary', 'Origin')
  }
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Authorization')
  res.setHeader('Access-Control-Allow-Methods', 'GET, POST, PATCH, OPTIONS')
  if (req.method === 'OPTIONS') {
    res.status(204).end()
    return
  }
  next()
})

function authenticate(req, res, next) {
  try {
    const header = req.headers.authorization || ''
    const token = header.startsWith('Bearer ') ? header.slice(7) : ''
    const user = findUserByToken(token)
    if (!user) {
      res.status(401).json({ code: 'UNAUTHORIZED', message: '登录已失效，请重新登录' })
      return
    }
    req.user = user
    next()
  } catch (error) {
    next(error)
  }
}

function route(handler) {
  return (req, res, next) => {
    try {
      handler(req, res, next)
    } catch (error) {
      next(error)
    }
  }
}

app.get(
  '/api/health',
  route((req, res) => {
    res.json({ status: 'ok', service: 'etrace-demo-backend', time: new Date().toISOString() })
  }),
)

app.post(
  '/api/auth/login',
  route((req, res) => {
    const { username, password } = req.body ?? {}
    if (!username || !password) {
      throw new ApiError(400, 'VALIDATION_ERROR', '请输入用户名和密码')
    }
    res.json(services.login(String(username), String(password)))
  }),
)

app.use('/api', authenticate)

app.get(
  '/api/meta/init',
  route((req, res) => {
    res.json(services.getMeta(req.user))
  }),
)

// 演示原型补充：管理员派单时的回收员下拉数据（核心契约未列出用户列表接口）
app.get(
  '/api/users',
  route((req, res) => {
    if (req.query.role === 'COLLECTOR') {
      res.json(services.listCollectors(req.user))
      return
    }
    throw new ApiError(400, 'VALIDATION_ERROR', '当前演示只支持按角色筛选回收员')
  }),
)

app.get(
  '/api/orders',
  route((req, res) => {
    res.json(services.listOrders(req.user, req.query))
  }),
)

app.post(
  '/api/orders',
  route((req, res) => {
    res.status(201).json(services.createOrder(req.user, req.body))
  }),
)

app.get(
  '/api/orders/:id',
  route((req, res) => {
    res.json(services.getOrder(req.user, req.params.id))
  }),
)

app.post(
  '/api/orders/:id/cancel',
  route((req, res) => {
    res.json(services.cancelOrder(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/assign',
  route((req, res) => {
    res.json(services.assignOrder(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/risk-ack',
  route((req, res) => {
    res.json(services.acknowledgeRisk(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/confirm-handover',
  route((req, res) => {
    res.json(services.confirmHandover(req.user, req.params.id))
  }),
)

app.post(
  '/api/orders/:id/collect',
  route((req, res) => {
    res.json(services.collectOrder(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/reject',
  route((req, res) => {
    res.json(services.rejectOrder(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/station/check-in',
  route((req, res) => {
    res.json(services.stationCheckIn(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/station/outbound',
  route((req, res) => {
    res.json(services.stationOutbound(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/recycler/receive',
  route((req, res) => {
    res.json(services.recyclerReceive(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/certificate',
  route((req, res) => {
    res.json(services.issueCertificate(req.user, req.params.id))
  }),
)

app.get(
  '/api/orders/:id/certificate',
  route((req, res) => {
    res.json(services.getCertificate(req.user, req.params.id))
  }),
)

app.post(
  '/api/orders/:id/exception',
  route((req, res) => {
    res.json(services.markException(req.user, req.params.id, req.body))
  }),
)

app.post(
  '/api/orders/:id/exception/resolve',
  route((req, res) => {
    res.json(services.resolveException(req.user, req.params.id, req.body))
  }),
)

app.patch('/api/admin/zones/:id', route((req, res) => {
  res.json(services.updateZone(req.user, req.params.id, req.body))
}))

app.patch(
  '/api/admin/categories/:id',
  route((req, res) => {
    res.json(services.updateCategory(req.user, req.params.id, req.body))
  }),
)

app.patch(
  '/api/admin/slots/:id',
  route((req, res) => {
    res.json(services.updateSlot(req.user, req.params.id, req.body))
  }),
)

// 开发演示用：清空内存订单，便于反复联调/截图
app.post(
  '/api/demo/reset',
  route((req, res) => {
    if (req.user.role !== 'ADMIN') {
      throw new ApiError(403, 'FORBIDDEN', '只有管理员可以重置演示数据')
    }
    resetDb()
    res.json({ ok: true, message: '演示数据已重置，请重新登录' })
  }),
)

app.use('/api', (req, res) => {
  res.status(404).json({ code: 'NOT_FOUND', message: '接口不存在' })
})

if (fs.existsSync(frontendDist)) {
  app.use(express.static(frontendDist, { index: false }))
  app.get('*', (req, res) => {
    res.sendFile(path.join(frontendDist, 'index.html'))
  })
} else {
  app.get('/', (req, res) => {
    res.type('text/plain; charset=utf-8').send(
      'ETrace 演示后端已启动。开发模式请运行 npm run dev，或先执行 npm run build 后访问本端口。',
    )
  })
}

app.use((error, req, res, _next) => {
  if (error instanceof ApiError) {
    res.status(error.status).json({ code: error.code, message: error.message, ...error.extra })
    return
  }
  console.error('[etrace] unexpected error:', error)
  res.status(500).json({ code: 'INTERNAL_ERROR', message: '演示后端内部错误' })
})

app.listen(PORT, '127.0.0.1', () => {
  console.log(`ETrace demo backend: http://127.0.0.1:${PORT}`)
  console.log('Demo accounts (password: 123456): resident1, resident2, collector1, station1, recycler1, admin1')
  console.log(`Built frontend: ${fs.existsSync(frontendDist) ? 'serving ' + frontendDist : 'not built yet'}`)
})
