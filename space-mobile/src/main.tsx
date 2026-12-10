import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import './index.css';
import App from './App.tsx';

const storedTheme = localStorage.getItem('theme');
const savedTheme = !storedTheme || storedTheme === 'signal' ? 'frutiger-metro' : storedTheme;
localStorage.setItem('theme', savedTheme);
document.documentElement.setAttribute('data-theme', savedTheme);

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>
);
