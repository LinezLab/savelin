import { describe, expect, it } from 'vitest'
import { APP_NAME } from '../lib/api'

describe('offline web companion', () => {
  it('has a stable app name', () => {
    expect(APP_NAME).toBe('Sonil')
  })
})
