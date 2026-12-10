/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: {
        'deep-space': '#0E1531',
        'klein-blue': '#2962FF',
        'electric-lime': '#CCFF58',
        'app-bg': 'var(--app-bg)',
        'app-panel': 'var(--app-panel)',
        'app-border': 'var(--app-border)',
        'app-text': 'var(--text-primary)',
        'app-muted': 'var(--text-secondary)',
        'app-accent': 'var(--app-accent)',
        'app-accent-hover': 'var(--app-accent-hover)',
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
