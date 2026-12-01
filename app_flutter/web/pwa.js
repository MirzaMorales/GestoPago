'use strict';

// Registro del service worker y aviso de "sin conexión".
(() => {
  const aviso = document.getElementById('sin-conexion');
  const actualizar = () => { aviso.hidden = navigator.onLine; };
  window.addEventListener('online', actualizar);
  window.addEventListener('offline', actualizar);
  actualizar();

  if (!('serviceWorker' in navigator)) return;

  window.addEventListener('load', async () => {
    try {
      await navigator.serviceWorker.register('sw.js');
      const registro = await navigator.serviceWorker.ready;
      // Incluye lo ya descargado (buffered) y lo que se pida después, para poder abrir sin conexión desde la 1.ª visita.
      new PerformanceObserver((lista) => {
        registro.active.postMessage({ tipo: 'guardar', urls: lista.getEntries().map((e) => e.name) });
      }).observe({ type: 'resource', buffered: true });
    } catch (error) {
      console.warn('No se pudo activar el modo sin conexión:', error);
    }
  });
})();
