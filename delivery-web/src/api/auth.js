import request from '@/utils/request'

// 路径 = /{服务名} + Controller 路径，网关按服务名转发（gateway application.yml 的 routes）

/** 1.1 注册，返回新用户 id */
export const register = (data) => request.post('/user-service/auth/register', data)

/** 1.2 登录，返回 LoginVO { token, expireTime, userId, username, nickname, role } */
export const login = (data) => request.post('/user-service/auth/login', data)

/** 1.3 退出登录：把当前 token 加入黑名单 */
export const logout = () => request.post('/user-service/auth/logout', null, { silent: true })
