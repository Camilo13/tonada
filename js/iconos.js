// Íconos dibujados a mano en SVG (24 × 24). Van dentro de la app para que funcionen sin internet.

const ICONOS = {
  inicio: '<path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z"/>',
  buscar: '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.6-3.6"/>',
  biblioteca: '<path d="M5 4v16M10 4v16"/><path d="m14.5 4.6 4.8 15"/>',
  descargar: '<path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2"/>',
  play: '<path class="relleno" d="M7 4.8v14.4a1 1 0 0 0 1.52.85l11.5-7.2a1 1 0 0 0 0-1.7L8.52 3.95A1 1 0 0 0 7 4.8z"/>',
  pausa: '<rect class="relleno" x="6" y="4" width="4.2" height="16" rx="1.2"/><rect class="relleno" x="13.8" y="4" width="4.2" height="16" rx="1.2"/>',
  siguiente: '<path class="relleno" d="M4 5.8v12.4a1 1 0 0 0 1.53.85l9.9-6.2a1 1 0 0 0 0-1.7l-9.9-6.2A1 1 0 0 0 4 5.8z"/><rect class="relleno" x="17.5" y="5" width="2.6" height="14" rx="1.1"/>',
  anterior: '<path class="relleno" d="M20 5.8v12.4a1 1 0 0 1-1.53.85l-9.9-6.2a1 1 0 0 1 0-1.7l9.9-6.2A1 1 0 0 1 20 5.8z"/><rect class="relleno" x="3.9" y="5" width="2.6" height="14" rx="1.1"/>',
  aleatorio: '<path d="M3 7h3l9 10h6"/><path d="M3 17h3l2.6-2.9"/><path d="M12.4 9.9 15 7h6"/><path d="m18 4 3 3-3 3"/><path d="m18 14 3 3-3 3"/>',
  repetir: '<path d="m17 2 3 3-3 3"/><path d="M4 11V9a4 4 0 0 1 4-4h12"/><path d="m7 22-3-3 3-3"/><path d="M20 13v2a4 4 0 0 1-4 4H4"/>',
  enOrden: '<path d="M4 6h16"/><path d="M4 12h16"/><path d="M4 18h13"/><path d="m16 15 3 3-3 3"/>',
  repetirUna: '<path d="m17 2 3 3-3 3"/><path d="M4 11V9a4 4 0 0 1 4-4h12"/><path d="m7 22-3-3 3-3"/><path d="M20 13v2a4 4 0 0 1-4 4H4"/><path d="M11 10.6 12.6 9.5v5"/>',
  corazon: '<path d="M12 20s-7.5-4.6-9.2-9.4C1.6 7.2 3.9 4 7.2 4c2 0 3.6 1.1 4.8 2.9C13.2 5.1 14.8 4 16.8 4c3.3 0 5.6 3.2 4.4 6.6C19.5 15.4 12 20 12 20z"/>',
  corazonLleno: '<path class="relleno-trazo" d="M12 20s-7.5-4.6-9.2-9.4C1.6 7.2 3.9 4 7.2 4c2 0 3.6 1.1 4.8 2.9C13.2 5.1 14.8 4 16.8 4c3.3 0 5.6 3.2 4.4 6.6C19.5 15.4 12 20 12 20z"/>',
  mas: '<circle class="relleno" cx="12" cy="5" r="1.7"/><circle class="relleno" cx="12" cy="12" r="1.7"/><circle class="relleno" cx="12" cy="19" r="1.7"/>',
  abajo: '<path d="m6 9 6 6 6-6"/>',
  atras: '<path d="m15 5-7 7 7 7"/>',
  adelante: '<path d="m9 5 7 7-7 7"/>',
  agregar: '<path d="M12 5v14M5 12h14"/>',
  basura: '<path d="M4 7h16"/><path d="M10 11v6M14 11v6"/><path d="M6 7l1 12.2A2 2 0 0 0 9 21h6a2 2 0 0 0 2-1.8L18 7"/><path d="M9 7V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V7"/>',
  editar: '<path d="M4 20h4.2L19.4 8.8a2.8 2.8 0 0 0-4-4L4.2 16z"/><path d="m13.5 6.5 4 4"/>',
  cola: '<path d="M3 6h18M3 12h18M3 18h12"/>',
  despues: '<path d="M3 6h11M3 11h11M3 16h7"/><path class="relleno" d="M15.5 13.2v7.6a.6.6 0 0 0 .92.5l5.6-3.8a.6.6 0 0 0 0-1l-5.6-3.8a.6.6 0 0 0-.92.5z"/>',
  listaMas: '<path d="M3 6h12M3 12h12M3 18h7"/><path d="M18 13v8M14 17h8"/>',
  quitar: '<circle cx="12" cy="12" r="9"/><path d="M8 12h8"/>',
  reloj: '<circle cx="12" cy="13.5" r="7.5"/><path d="M12 9.5v4l2.5 2"/><path d="M9.5 2.5h5"/>',
  recientes: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.5 2"/>',
  estrella: '<path d="m12 3.2 2.7 5.5 6 .9-4.35 4.25 1.03 6L12 17l-5.38 2.85 1.03-6L3.3 9.6l6-.9z"/>',
  check: '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
  checkCirculo: '<circle cx="12" cy="12" r="9"/><path d="m8 12.3 2.8 2.8L16.2 9.6"/>',
  cerrar: '<path d="M6 6l12 12M18 6 6 18"/>',
  celular: '<rect x="6" y="2" width="12" height="20" rx="2.5"/><path d="M11 18h2"/>',
  enlace: '<path d="M10 14a4.5 4.5 0 0 0 6.4 0l3-3a4.5 4.5 0 0 0-6.4-6.4l-1 1"/><path d="M14 10a4.5 4.5 0 0 0-6.4 0l-3 3a4.5 4.5 0 0 0 6.4 6.4l1-1"/>',
  mundo: '<circle cx="12" cy="12" r="9"/><path d="M3 12h18"/><path d="M12 3c2.4 2.5 3.6 5.5 3.6 9s-1.2 6.5-3.6 9c-2.4-2.5-3.6-5.5-3.6-9S9.6 5.5 12 3z"/>',
  ajustes: '<path d="M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1"/><circle cx="15" cy="6" r="2"/><circle cx="9" cy="12" r="2"/><circle cx="17" cy="18" r="2"/>',
  nota: '<path d="M9 18V5.5l11-2V16"/><circle cx="6" cy="18" r="3"/><circle cx="17" cy="16" r="3"/>',
  sinRed: '<path d="M3 3l18 18"/><path d="M8.5 16.4a5 5 0 0 1 7 0"/><path d="M5 12.9a10 10 0 0 1 4.2-2.5"/><path d="M14.8 10.4A10 10 0 0 1 19 12.9"/><path d="M2 9.3a15 15 0 0 1 4.3-2.8"/><path d="M10.6 5.6A15 15 0 0 1 22 9.3"/><path d="M12 20h.01"/>',
  wifi: '<path d="M2 9.3a15 15 0 0 1 20 0"/><path d="M5 12.9a10 10 0 0 1 14 0"/><path d="M8.5 16.4a5 5 0 0 1 7 0"/><path d="M12 20h.01"/>',
  reintentar: '<path d="M20 11.5A8 8 0 1 1 17.7 6"/><path d="M20 3.5V9h-5.5"/>',
  escudo: '<path d="M12 3 4.5 6v5.5c0 4.6 3.2 8.5 7.5 9.5 4.3-1 7.5-4.9 7.5-9.5V6z"/><path d="m8.7 12 2.3 2.3 4.4-4.4"/>',
  sol: '<circle cx="12" cy="12" r="4"/><path d="M12 2.5v2M12 19.5v2M4.6 4.6 6 6M18 18l1.4 1.4M2.5 12h2M19.5 12h2M4.6 19.4 6 18M18 6l1.4-1.4"/>',
  luna: '<path d="M20 14.2A8.2 8.2 0 1 1 9.8 4a6.6 6.6 0 0 0 10.2 10.2z"/>',
  auto: '<circle cx="12" cy="12" r="8.5"/><path class="relleno" d="M12 3.5v17a8.5 8.5 0 0 0 0-17z"/>',
  persona: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>',
  carpeta: '<path d="M3 7.5A2.5 2.5 0 0 1 5.5 5H9l2 2.2h7.5A2.5 2.5 0 0 1 21 9.7v7.8a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 17.5z"/>',
  disco: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="2.5"/>',
  lista: '<path d="M3 6h13M3 12h13M3 18h8"/><circle cx="17.5" cy="18" r="2.5"/><path d="M20 18V9.5"/>',
  instalar: '<rect x="6" y="2" width="12" height="20" rx="2.5"/><path d="M12 6.5v7.5"/><path d="m9 11 3 3 3-3"/>',
  auriculares: '<path d="M4 15v-3a8 8 0 0 1 16 0v3"/><rect x="3" y="14" width="4.5" height="7" rx="1.5"/><rect x="16.5" y="14" width="4.5" height="7" rx="1.5"/>',
  detener: '<rect class="relleno" x="6.5" y="6.5" width="11" height="11" rx="2"/>',
  pausaCirculo: '<circle cx="12" cy="12" r="9"/><path d="M10 9v6M14 9v6"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5"/><path d="M12 7.8h.01"/>',
};

export function icono(nombre, clase = '') {
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  svg.setAttribute('viewBox', '0 0 24 24');
  svg.setAttribute('class', `ico${clase ? ' ' + clase : ''}`);
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('focusable', 'false');
  svg.innerHTML = ICONOS[nombre] || ICONOS.nota;
  return svg;
}
