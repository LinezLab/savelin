import { describe, expect, it } from 'vitest'
import { APP_NAME, fetchInfo } from './api'

describe('offline web companion API', () => {
  it('has a stable app name', () => {
    expect(APP_NAME).toBe('Sonil')
  })
  it('returns null when info is unreachable', async () => {
    expect(await fetchInfo()).toBeNull()
  })
})
