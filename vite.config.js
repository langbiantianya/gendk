import { LegacySvelteKitPWA } from '@vite-pwa/sveltekit/legacy';
import tailwindcss from '@tailwindcss/vite';
import { sveltekit } from '@sveltejs/kit/vite';
import { defineConfig } from 'vite';

export default defineConfig({
	plugins: [
		tailwindcss(),
		sveltekit(),
		LegacySvelteKitPWA({
			registerType: 'autoUpdate',
			injectRegister: 'script-defer',
			manifest: {
				name: '定开项目生成器',
				short_name: '定开项目生成器',
				description: '摸个鱼吧',
				lang: 'zh-CN',
				start_url: '/',
				scope: '/',
				display: 'standalone',
				background_color: '#2d2c2c',
				theme_color: '#2d2c2c',
				icons: [
					{
						src: '/pwa-192x192.png',
						sizes: '192x192',
						type: 'image/png',
						purpose: 'any'
					},
					{
						src: '/pwa-512x512.png',
						sizes: '512x512',
						type: 'image/png',
						purpose: 'any'
					},
					{
						src: '/pwa-maskable-512x512.png',
						sizes: '512x512',
						type: 'image/png',
						purpose: 'maskable'
					}
				]
			},
			maximumFileSizeToCacheInBytes: 20 * 1024 * 1024,
			generateSW: {
				cleanupOutdatedCaches: true,
				clientsClaim: true,
				skipWaiting: true,
				globPatterns: [
					'client/**/*.{js,css,html,ico,png,svg,webp,webmanifest,wasm,jpg}',
					'prerendered/**/*.{html,json}'
				]
			}
		})
	]
});
