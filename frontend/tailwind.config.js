/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: {
        graphite: '#1a1a1a',
        emerald: '#10b981',
        champagne: '#f6e5c0',
        dark: '#0f0f0f'
      }
    },
  },
  plugins: [],
}
