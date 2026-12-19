'use strict';
/**
 * Funciones puras de limpieza de nombres para la migración v1 → v2.
 * Sin dependencias de Firebase: se pueden probar con `node scripts/migracion-v2/normalizacion.test.js`.
 * La app (Normalizacion.kt) y la integración de Home Assistant (normalizacion.py) tienen copias que deben coincidir.
 */

// Emojis, selectores de variación, modificadores de tono y caracteres de ancho cero.
const EMOJI = /[\p{Extended_Pictographic}\u{FE0F}\u{200B}-\u{200D}\u{2060}\u{1F3FB}-\u{1F3FF}]/gu;

/** Quita emojis y espacios sobrantes. Mantiene mayúsculas y acentos. */
function limpiar(s) {
  return String(s || '').replace(EMOJI, '').replace(/\s+/g, ' ').trim();
}

/** Primera letra en mayúscula, resto tal cual ("pimientos del Piquillo" → "Pimientos del Piquillo"). */
function capitalizar(s) {
  return s ? s.charAt(0).toLocaleUpperCase('es') + s.slice(1) : s;
}

/** Forma canónica para comparar: minúsculas, sin acentos, sin emojis ni signos. */
function normalizar(s) {
  return limpiar(s)
    .toLowerCase()
    .normalize('NFD').replace(/\p{Diacritic}/gu, '')
    .replace(/[^a-z0-9ñ ]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

/**
 * Clave para detectar duplicados ignorando plurales sencillos:
 * "Berenjenas" ≈ "berenjena", "Huevos" ≈ "huevo", "Limones" ≈ "limón", "Brócoli" ≈ "Brocoli".
 */
function clave(s) {
  return normalizar(s).split(' ').filter(w => !CONECTORES.has(w)).map(singular).join(' ');
}

// Palabras que no distinguen un producto de otro: "Caldo de pescado" ≈ "Caldo pescado".
const CONECTORES = new Set(['de', 'del']);

function singular(w) {
  if (w.length <= 3 || !w.endsWith('s')) return w;
  let r = w.slice(0, -1);                                // tomates → tomate, huevos → huevo
  if (/[lnrdz]e$/.test(r) && r.length > 4) r = r.slice(0, -1); // limones → limon, panes → pan
  return r;
}

/** Id de documento estable a partir de un nombre ("Cebolla roja" → "cebolla-roja"). */
function slug(s) {
  return normalizar(s).replace(/ /g, '-').slice(0, 80) || 'sin-nombre';
}

/** Distancia de edición (Levenshtein) para tolerar erratas: "alilñado" ≈ "aliñado". */
function distancia(a, b) {
  const d = Array.from({ length: a.length + 1 }, (_, i) => [i, ...Array(b.length).fill(0)]);
  for (let j = 1; j <= b.length; j++) d[0][j] = j;
  for (let i = 1; i <= a.length; i++) {
    for (let j = 1; j <= b.length; j++) {
      d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
    }
  }
  return d[a.length][b.length];
}

/**
 * ¿Es este hueco del menú una comida fuera de casa? (restaurante, casa de familia, celebración…)
 * Los patrones vienen de los datos reales del menú v1.
 */
function esFueraDeCasa(texto) {
  const n = normalizar(texto);
  return /^(fuera|salimos|sorpresa)$/.test(n)
    || /\b(cumple|cumpleanos|feria|venta|restaurante|bar|navidad|nochebuena|boda|bautizo|comunion)\b/.test(n)
    || /^casa\b/.test(n)
    || /\bpas?\b/.test(n); // "pa"/"pas" = (casa de los) padres: "Pas de Laura", "Cocido pa Laura"
}

const UNIDAD = '(?:g|gr|grs|kg|mg|ml|cl|l|ud|uds|unidad(?:es)?|cucharadas?|cdas?|tazas?|latas?|botes?|dientes?)';

/**
 * Separa la cantidad de un ingrediente escrito con ella en el nombre:
 *   "250g harina"       → { nombre: "Harina", cantidad: "250 g" }
 *   "50 g Maizena"      → { nombre: "Maizena", cantidad: "50 g" }
 *   "Limones 2 🍋"      → { nombre: "Limones", cantidad: "2" }
 *   "Cebolla"           → { nombre: "Cebolla", cantidad: "" }
 */
function separarCantidad(texto) {
  const t = limpiar(texto);
  let m = t.match(new RegExp(`^(\\d+(?:[.,]\\d+)?)\\s*(${UNIDAD})?\\.?\\s+(?:de\\s+)?(.+)$`, 'i'));
  if (m) return { nombre: capitalizar(m[3].trim()), cantidad: [m[1], m[2]].filter(Boolean).join(' ') };
  m = t.match(new RegExp(`^(.+?)\\s+(\\d+(?:[.,]\\d+)?)\\s*(${UNIDAD})?$`, 'i'));
  if (m) return { nombre: capitalizar(m[1].trim()), cantidad: [m[2], m[3]].filter(Boolean).join(' ') };
  return { nombre: capitalizar(t), cantidad: '' };
}

/** Icono propio para cada sección según su nombre (los iconos se dibujan en la app). */
function iconoSeccion(nombre) {
  const n = normalizar(nombre);
  if (/fresco|fruta|verdura/.test(n)) return 'fresco';
  if (/carn/.test(n)) return 'carne';
  if (/pesca|marisco/.test(n)) return 'pescado';
  if (/lacteo|leche/.test(n)) return 'lacteo';
  if (/pan|bolleria/.test(n)) return 'pan';
  if (/conserva|despensa/.test(n)) return 'conserva';
  if (/limpieza|higiene|drogueria/.test(n)) return 'limpieza';
  if (/bebida/.test(n)) return 'bebida';
  if (/congelado/.test(n)) return 'congelado';
  if (/medicament|farmacia|botiquin/.test(n)) return 'farmacia';
  return 'varios';
}

module.exports = { limpiar, capitalizar, normalizar, clave, slug, distancia, esFueraDeCasa, separarCantidad, iconoSeccion };
