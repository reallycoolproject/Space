import { useEffect, useRef, useState } from 'react';

export interface ViewportMetrics {
  width: number;
  height: number;
  isCompactPhone: boolean;
  isLargePhone: boolean;
  isTablet: boolean;
  keyboardOpen: boolean;
  railWidth: number;
}

export function useViewportMetrics(): ViewportMetrics {
  const [metrics, setMetrics] = useState<ViewportMetrics>(() => {
    const w = typeof window !== 'undefined' ? window.innerWidth : 390;
    const h = typeof window !== 'undefined' ? window.innerHeight : 844;
    return {
      width: w,
      height: h,
      isCompactPhone: w < 360,
      isLargePhone: w >= 412 && w < 768,
      isTablet: w >= 768,
      keyboardOpen: false,
      railWidth: w < 360 ? 58 : w >= 768 ? 74 : 66,
    };
  });

  useEffect(() => {
    const baseHeightRef = { value: window.innerHeight };

    const update = () => {
      const w = window.innerWidth;
      const vvHeight = window.visualViewport?.height ?? window.innerHeight;
      if (vvHeight > baseHeightRef.value) {
        baseHeightRef.value = vvHeight;
      }
      const keyboardOpen = baseHeightRef.value - vvHeight > 140;
      setMetrics({
        width: w,
        height: vvHeight,
        isCompactPhone: w < 360,
        isLargePhone: w >= 412 && w < 768,
        isTablet: w >= 768,
        keyboardOpen,
        railWidth: w < 360 ? 58 : w >= 768 ? 74 : 66,
      });
    };

    update();
    window.addEventListener('resize', update);
    window.visualViewport?.addEventListener('resize', update);
    return () => {
      window.removeEventListener('resize', update);
      window.visualViewport?.removeEventListener('resize', update);
    };
  }, []);

  return metrics;
}

interface HorizontalSwipeOptions {
  onSwipeRight?: () => void;
  onSwipeLeft?: () => void;
  thresholdPx?: number;
  disabled?: boolean;
}

export function useHorizontalSwipe({
  onSwipeRight,
  onSwipeLeft,
  thresholdPx = 68,
  disabled = false,
}: HorizontalSwipeOptions) {
  const startRef = useRef<{ x: number; y: number; time: number; blocked: boolean } | null>(null);
  const [dragOffsetX, setDragOffsetX] = useState(0);

  const isScrollableAncestor = (target: EventTarget | null) => {
    let el = target instanceof HTMLElement ? target : null;
    while (el) {
      if (el.dataset.noSwipe === 'true') return true;
      if (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.tagName === 'SELECT') return true;
      if (el.classList.contains('overflow-x-auto') && el.scrollWidth > el.clientWidth + 4) {
        return true;
      }
      el = el.parentElement;
    }
    return false;
  };

  const onTouchStart = (e: React.TouchEvent) => {
    if (disabled || e.touches.length !== 1) return;
    const touch = e.touches[0];
    startRef.current = {
      x: touch.clientX,
      y: touch.clientY,
      time: Date.now(),
      blocked: isScrollableAncestor(e.target),
    };
    setDragOffsetX(0);
  };

  const onTouchMove = (e: React.TouchEvent) => {
    const start = startRef.current;
    if (!start || start.blocked || disabled || e.touches.length !== 1) return;
    const touch = e.touches[0];
    const dx = touch.clientX - start.x;
    const dy = touch.clientY - start.y;
    if (Math.abs(dy) > Math.abs(dx) * 0.9 && Math.abs(dy) > 14) {
      start.blocked = true;
      setDragOffsetX(0);
      return;
    }
    if (Math.abs(dx) > 18 && Math.abs(dx) > Math.abs(dy) * 1.25) {
      if ((dx > 0 && onSwipeRight) || (dx < 0 && onSwipeLeft)) {
        setDragOffsetX(Math.max(-96, Math.min(96, dx * 0.45)));
      }
    }
  };

  const onTouchEnd = (e: React.TouchEvent) => {
    const start = startRef.current;
    startRef.current = null;
    setDragOffsetX(0);
    if (!start || start.blocked || disabled || e.changedTouches.length === 0) return;
    const touch = e.changedTouches[0];
    const dx = touch.clientX - start.x;
    const dy = touch.clientY - start.y;
    const dt = Date.now() - start.time;
    const velocity = dt > 0 ? Math.abs(dx) / dt : 0;

    if (Math.abs(dx) > Math.abs(dy) * 1.35 && (Math.abs(dx) >= thresholdPx || (Math.abs(dx) >= 42 && velocity > 0.45))) {
      if (dx > 0 && onSwipeRight) {
        onSwipeRight();
      } else if (dx < 0 && onSwipeLeft) {
        onSwipeLeft();
      }
    }
  };

  return {
    dragOffsetX,
    swipeHandlers: {
      onTouchStart,
      onTouchMove,
      onTouchEnd,
    },
  };
}
