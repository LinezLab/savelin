import { defineConfig } from 'vite'
import preact from '@preact/preset-vite'

export default defineConfig({
  base: './',
  plugins: [preact()],
  build: {
    outDir: 'dist',
    // Keep the bundle small: no source maps in production, external assets only.
    sourcemap: false,
    assetsInlineLimit: 0,
    cssCodeSplit: false,
    modulePreload: { polyfill: false },
    reportCompressedSize: true,
  },
  server: {
    // The dev server proxies /api to a locally running phone server for development only.
    proxy: {
      '/api': { target: 'https://192.168.1.100:8443', changeOrigin: true, secure: false },
    },
  },
})
