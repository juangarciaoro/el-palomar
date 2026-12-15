#!/usr/bin/env node
'use strict';
/**
 * Migración de datos v1 → v2 (ver docs/PLAN-v2.md §4).
 *
 * Lee las colecciones v1 de cada hogar (categorias, productos, compra, recetas, comidas) y genera
 * las colecciones v2 (secciones, catalogo, lista, recetario, fotos, menu) con los datos limpios.
 * NUNCA modifica ni borra colecciones v1: la v1 puede seguir usándose mientras tanto.
 *
 * Uso:
 *   node scripts/migracion-v2/migrar.js                    → simulación: solo genera el informe
 *   node scripts/migracion-v2/migrar.js --escribir         → borra las colecciones v2 y las reescribe
 *   opciones: --hogar=<id>  (solo ese hogar)   --informe=<ruta.md>
 *
 * Es repetible: cada ejecución con --escribir deja las colecciones v2 como una copia limpia de la v1.
 */

const admin = require('firebase-admin');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { Jimp } = require('jimp');
const N = require('./normalizacion');

const ARGS = process.argv.slice(2);
const ESCRIBIR = ARGS.includes('--escribir');
const SOLO_HOGAR = (ARGS.find(a => a.startsWith('--hogar=')) || '').split('=')[1] || null;
const INFORME = (ARGS.find(a => a.startsWith('--informe=')) || '').split('=')[1]
  || path.join(os.tmpdir(), 'el-palomar-informe-migracion.md');

/** Únicas colecciones que este script puede borrar. Nunca añadir aquí nombres de la v1. */
const COLECCIONES_V2 = ['secciones', 'catalogo', 'lista', 'recetario', 'fotos', 'menu'];

const SA = path.join(__dirname, '..', '..', 'el-palomar-abed2-firebase-adminsdk-fbsvc-f2ea8d5793.json');
admin.initializeApp({ credential: admin.credential.cert(JSON.parse(fs.readFileSync(SA, 'utf8'))) });
const db = admin.firestore();
const AHORA = admin.firestore.Timestamp.now();

// Correcciones manuales. Se escriben con nombres normales; aquí se pasan a su clave normalizada.
const CORR = (() => {
  const c = JSON.parse(fs.readFileSync(path.join(__dirname, 'correcciones.json'), 'utf8'));
  const porClave = (obj, valorEsClave = false) => Object.fromEntries(Object.entries(obj || {})
    .filter(([k]) => !k.startsWith('_'))
    .map(([k, v]) => [N.clave(k), valorEsClave ? N.clave(v) : v]));
  return {
    seccionDeProducto: porClave(c.seccionDeProducto),
    nombreDeProducto: porClave(c.nombreDeProducto),
    fusionarProductos: porClave(c.fusionarProductos, true),
    nombreDeSeccion: porClave(c.nombreDeSeccion),
    omitirSecciones: (c.omitirSecciones || []).map(N.clave),
    omitirProductos: (c.omitirProductos || []).map(N.clave),
  };
})();

const informe = [];
const log = (...l) => informe.push(...l);

// ─── utilidades ──────────────────────────────────────────────────────────────

const docs = async ref => (await ref.get()).docs.map(d => ({ id: d.id, ...d.data() }));

/** Elige el nombre más repetido; en empate, el que tiene acentos (más "correcto"), luego el más corto. */
function mejorNombre(variantes) {
  return [...variantes.entries()].sort((a, b) =>
    b[1] - a[1]
    || (/[áéíóúñ]/i.test(b[0]) ? 1 : 0) - (/[áéíóúñ]/i.test(a[0]) ? 1 : 0)
    || a[0].length - b[0].length)[0][0];
}

async function miniatura(base64) {
  const img = await Jimp.read(Buffer.from(base64, 'base64'));
  img.scaleToFit({ w: 200, h: 200 });
  return (await img.getBuffer('image/jpeg', { quality: 70 })).toString('base64');
}

function separarDataUrl(dataUrl) {
  const m = /^data:(image\/[\w+.-]+);base64,(.+)$/.exec(dataUrl || '');
  return m ? { mime: m[1], datos: m[2] } : null;
}

// ─── migración de un hogar ───────────────────────────────────────────────────

async function migrarHogar(hogar) {
  const ref = db.collection('hogares').doc(hogar.id);
  const [categorias, productos, compra, recetas, comidas, miembros] = await Promise.all(
    ['categorias', 'productos', 'compra', 'recetas', 'comidas', 'members'].map(c => docs(ref.collection(c))));

  // Nombre visible → uid (la v1 guardaba quién hizo algo por su nombre, no por uid).
  const perfiles = await Promise.all(miembros.map(m => db.collection('users').doc(m.id).get()));
  const uidPorNombre = new Map(perfiles.filter(p => p.exists).map(p => [N.normalizar(p.data().displayName), p.id]));
  const uidDe = nombre => uidPorNombre.get(N.normalizar(nombre)) || null;

  log(`\n## Hogar «${hogar.nombre}» (${hogar.id})`, '',
    `v1: ${categorias.length} categorías · ${productos.length} productos · ${compra.length} en la compra · ${recetas.length} recetas · ${comidas.length} días de menú · ${miembros.length} miembros`, '');

  // 1. SECCIONES — categorías v1 deduplicadas por nombre normalizado.
  const secciones = new Map(); // clave → { id, nombre, icono, orden }
  const seccionDe = (cat, ordenV1 = 999) => {
    const limpio = N.capitalizar(N.limpiar(cat || 'Varios')) || 'Varios';
    const k = N.clave(limpio);
    if (CORR.omitirSecciones.includes(k)) return seccionDe('Varios');
    if (!secciones.has(k)) {
      const nombre = CORR.nombreDeSeccion[k] || limpio;
      secciones.set(k, { id: N.slug(nombre), nombre, icono: N.iconoSeccion(nombre), orden: ordenV1, origen: [] });
    }
    const s = secciones.get(k);
    s.orden = Math.min(s.orden, ordenV1);
    if (cat && !s.origen.includes(cat)) s.origen.push(cat);
    return s;
  };
  categorias.forEach(c => {
    if (!CORR.omitirSecciones.includes(N.clave(N.limpiar(c.name)))) seccionDe(`${c.name}`, typeof c.order === 'number' ? c.order : 999);
  });
  seccionDe('Varios');

  // 2. CATÁLOGO — productos v1 + lo que aparece en la compra y en recetas, agrupado por clave.
  const claveFinal = nombre => { const k = N.clave(nombre); return CORR.fusionarProductos[k] || k; };
  const grupos = new Map(); // clave → { variantes: Map(nombre→n), originales:Set, votos: Map(seccionClave→n) }
  const anotar = (texto, cat, peso) => {
    const { nombre } = N.separarCantidad(texto);
    if (!nombre) return null;
    const k = claveFinal(nombre);
    if (CORR.omitirProductos.includes(k)) return null;
    if (!grupos.has(k)) grupos.set(k, { variantes: new Map(), originales: new Set(), votos: new Map() });
    const g = grupos.get(k);
    g.variantes.set(nombre, (g.variantes.get(nombre) || 0) + peso);
    g.originales.add(texto);
    if (cat) { const s = seccionDe(cat); g.votos.set(s.id, (g.votos.get(s.id) || 0) + peso); }
    return k;
  };
  productos.forEach(p => anotar(p.name, p.cat, 3));
  compra.forEach(i => anotar(i.name, i.cat, 1));
  recetas.forEach(r => (r.ingredients || []).forEach(i => anotar(typeof i === 'object' ? i.name : i, typeof i === 'object' ? i.cat : null, 1)));

  const catalogo = new Map(); // id → { id, nombre, nombreNorm, seccionId, originales }
  const productoPorClave = new Map(); // clave → producto
  const idsSeccion = new Set([...secciones.values()].map(s => s.id));
  for (const [k, g] of grupos) {
    const nombre = CORR.nombreDeProducto[k] || mejorNombre(g.variantes);
    let seccionId = [...g.votos.entries()].sort((a, b) => b[1] - a[1])[0]?.[0] || seccionDe('Varios').id;
    if (!idsSeccion.has(seccionId)) seccionId = seccionDe('Varios').id;
    // La corrección manual manda, aunque cree una sección nueva (p. ej. «Medicamentos»).
    if (CORR.seccionDeProducto[k]) seccionId = seccionDe(CORR.seccionDeProducto[k]).id;
    const id = N.slug(nombre);
    if (catalogo.has(id)) {
      // Dos grupos han acabado con el mismo nombre final: se fusionan en uno.
      const p = catalogo.get(id);
      g.originales.forEach(o => p.originales.push(o));
      productoPorClave.set(k, p);
      continue;
    }
    const p = { id, nombre, nombreNorm: N.normalizar(nombre), seccionId, originales: [...g.originales] };
    catalogo.set(id, p);
    productoPorClave.set(k, p);
  }
  const productoDe = texto => productoPorClave.get(claveFinal(N.separarCantidad(texto).nombre));

  // 3. LISTA DE LA COMPRA
  const lista = compra.map(i => {
    const p = productoDe(i.name);
    return {
      id: i.id,
      datos: {
        nombre: p ? p.nombre : N.capitalizar(N.limpiar(i.name)),
        productoId: p ? p.id : null,
        seccionId: p ? p.seccionId : seccionDe(i.cat).id,
        unidades: Number(i.units) > 0 ? Number(i.units) : 1,
        cogido: !!i.checked,
        anadidoPor: uidDe(i.addedBy),
        creado: i.createdAt || AHORA,
      },
    };
  });

  // 4. MENÚ (primero, para deducir si cada receta es de almuerzo o de cena)
  const recetaPorClave = new Map(recetas.map(r => [N.clave(r.name), r]));
  // Si no coincide exacta, se acepta una errata pequeña ("alilñado" ≈ "aliñado") en textos largos.
  const buscarReceta = t => recetaPorClave.get(N.clave(t)) || (N.normalizar(t).length >= 10
    ? recetas.find(r => N.distancia(N.normalizar(t), N.normalizar(r.name)) <= 2) : undefined);
  const usos = new Map(); // recetaId → { comida, cena }
  const sinReceta = new Map(); // texto → veces
  const fuera = new Map(); // texto → veces
  const corregidos = new Map(); // "texto → receta" → veces
  const hueco = (texto, notas, franja) => {
    const t = N.limpiar(texto);
    if (!t) return null;
    if (N.esFueraDeCasa(t)) {
      fuera.set(t, (fuera.get(t) || 0) + 1);
      return { tipo: 'fuera', recetaId: null, texto: /^(fuera|salimos)$/i.test(t) ? '' : t, notas: N.limpiar(notas) };
    }
    const r = buscarReceta(t);
    if (r) {
      if (N.clave(t) !== N.clave(r.name)) { const k = `${t} → ${r.name}`; corregidos.set(k, (corregidos.get(k) || 0) + 1); }
      const u = usos.get(r.id) || { comida: 0, cena: 0 };
      u[franja]++; usos.set(r.id, u);
      return { tipo: 'receta', recetaId: r.id, texto: N.limpiar(r.name), notas: N.limpiar(notas) };
    }
    sinReceta.set(t, (sinReceta.get(t) || 0) + 1);
    return { tipo: 'texto', recetaId: null, texto: t, notas: N.limpiar(notas) };
  };
  const menu = comidas
    .filter(d => /^\d{4}-\d{2}-\d{2}$/.test(d.id))
    .map(d => ({
      id: d.id,
      datos: {
        comida: hueco(d.comida, d.comidaNotes, 'comida'),
        cena: hueco(d.cena, d.cenaNotes, 'cena'),
        actualizadoPor: uidDe(d.updatedBy),
        actualizado: d.updatedAt || AHORA,
      },
    }));

  // 5. RECETARIO + FOTOS
  const recetario = [];
  const fotos = [];
  let bytesMiniaturas = 0;
  for (const r of recetas) {
    const u = usos.get(r.id) || { comida: 0, cena: 0 };
    const total = u.comida + u.cena;
    const momento = total === 0 ? 'ambos' : u.comida / total >= 0.75 ? 'almuerzo' : u.cena / total >= 0.75 ? 'cena' : 'ambos';
    const foto = separarDataUrl(r.photoData);
    let mini = null;
    if (foto) {
      try { mini = await miniatura(foto.datos); bytesMiniaturas += mini.length; fotos.push({ id: r.id, datos: { datos: foto.datos, mime: foto.mime, actualizado: AHORA } }); }
      catch (e) { log(`- ⚠️ Foto ilegible en «${r.name}»: ${e.message}`); }
    }
    recetario.push({
      id: r.id,
      datos: {
        nombre: N.capitalizar(N.limpiar(r.name)),
        enlace: (r.link || '').trim(),
        momento,
        ingredientes: (r.ingredients || []).map(i => {
          const texto = typeof i === 'object' ? i.name : i;
          const { nombre, cantidad } = N.separarCantidad(texto);
          const p = productoDe(texto);
          return { nombre: p ? p.nombre : nombre, cantidad, productoId: p ? p.id : null };
        }),
        miniatura: mini,
        tieneFoto: !!mini,
        creadoPor: uidDe(r.addedBy),
        creado: r.createdAt || AHORA,
        usosComida: u.comida,
        usosCena: u.cena,
      },
    });
  }

  // ─── informe ───
  const listaSecciones = [...secciones.values()].sort((a, b) => a.orden - b.orden || a.nombre.localeCompare(b.nombre, 'es'));
  listaSecciones.forEach((s, i) => { s.orden = i; });
  const productosPorSeccion = new Map();
  for (const p of catalogo.values()) {
    if (!productosPorSeccion.has(p.seccionId)) productosPorSeccion.set(p.seccionId, []);
    productosPorSeccion.get(p.seccionId).push(p.nombre);
  }

  log(`### Secciones (${secciones.size}, antes ${categorias.length} categorías)`, '');
  listaSecciones.forEach(s => log(`- **${s.nombre}** · icono \`${s.icono}\` · ${(productosPorSeccion.get(s.id) || []).length} productos · de: ${s.origen.map(o => `«${o}»`).join(', ') || '(nueva)'}`));

  const fusiones = [...catalogo.values()].filter(p => p.originales.length > 1)
    .sort((a, b) => a.nombre.localeCompare(b.nombre, 'es'));
  log('', `### Catálogo: ${catalogo.size} productos (antes ${productos.length} en el catálogo v1)`, '',
    `#### Fusiones y limpiezas (${fusiones.length}) — revisar que ninguna junte cosas distintas`, '');
  fusiones.forEach(p => log(`- **${p.nombre}** ← ${p.originales.map(o => `«${o}»`).join(', ')}`));

  log('', '#### Productos por sección — revisar los que estén en la sección equivocada', '');
  listaSecciones.forEach(s => {
    const ps = (productosPorSeccion.get(s.id) || []).sort((a, b) => a.localeCompare(b, 'es'));
    if (ps.length) log(`- **${s.nombre}** (\`${s.id}\`): ${ps.join(', ')}`);
  });

  const conCantidad = recetario.flatMap(r => r.datos.ingredientes.filter(i => i.cantidad).map(i => `${r.datos.nombre}: ${i.cantidad} ${i.nombre}`));
  log('', `### Recetario: ${recetario.length} recetas · ${fotos.length} fotos (miniaturas: ${Math.round(bytesMiniaturas / 1024)} KB en total)`, '');
  const porMomento = m => recetario.filter(r => r.datos.momento === m).map(r => r.datos.nombre);
  log(`- Almuerzo (${porMomento('almuerzo').length}): ${porMomento('almuerzo').join(', ')}`,
    `- Cena (${porMomento('cena').length}): ${porMomento('cena').join(', ')}`,
    `- Ambos / sin datos (${porMomento('ambos').length}): ${porMomento('ambos').join(', ')}`,
    `- Cantidades separadas del nombre: ${conCantidad.join(' · ') || 'ninguna'}`);

  const nReceta = menu.reduce((n, d) => n + ['comida', 'cena'].filter(f => d.datos[f]?.tipo === 'receta').length, 0);
  const nTexto = menu.reduce((n, d) => n + ['comida', 'cena'].filter(f => d.datos[f]?.tipo === 'texto').length, 0);
  const nFuera = menu.reduce((n, d) => n + ['comida', 'cena'].filter(f => d.datos[f]?.tipo === 'fuera').length, 0);
  log('', `### Menú: ${menu.length} días · ${nReceta} huecos enlazados a receta · ${nFuera} fuera de casa · ${nTexto} como texto libre`, '',
    `Fuera de casa: ${[...fuera.entries()].map(([t, n]) => `${t} (${n})`).join(' · ') || '—'}`, '',
    `Enlazados pese a una errata: ${[...corregidos.entries()].map(([t, n]) => `${t} (${n})`).join(' · ') || '—'}`, '',
    'Textos que no coinciden con ninguna receta (veces):', '',
    [...sinReceta.entries()].sort((a, b) => b[1] - a[1]).map(([t, n]) => `${t} (${n})`).join(' · ') || '—');

  log('', `### Lista de la compra: ${lista.length} elementos`, '',
    lista.map(i => `${i.datos.nombre} ×${i.datos.unidades}${i.datos.cogido ? ' (cogido)' : ''} → \`${i.datos.seccionId}\``).join(' · ') || '—');

  // ─── escritura ───
  if (!ESCRIBIR) return;
  for (const c of COLECCIONES_V2) await db.recursiveDelete(ref.collection(c));
  const w = db.bulkWriter();
  listaSecciones.forEach(s => w.set(ref.collection('secciones').doc(s.id), { nombre: s.nombre, icono: s.icono, orden: s.orden, creado: AHORA }));
  for (const p of catalogo.values()) w.set(ref.collection('catalogo').doc(p.id), { nombre: p.nombre, nombreNorm: p.nombreNorm, seccionId: p.seccionId, creado: AHORA });
  lista.forEach(i => w.set(ref.collection('lista').doc(i.id), i.datos));
  recetario.forEach(r => w.set(ref.collection('recetario').doc(r.id), r.datos));
  fotos.forEach(f => w.set(ref.collection('fotos').doc(f.id), f.datos));
  menu.forEach(d => w.set(ref.collection('menu').doc(d.id), d.datos));
  await w.close();
  log('', `✅ Escrito en Firestore: ${secciones.size} secciones, ${catalogo.size} productos, ${lista.length} en la lista, ${recetario.length} recetas, ${fotos.length} fotos, ${menu.length} días de menú.`);
}

// ─── principal ───────────────────────────────────────────────────────────────

(async () => {
  log(`# Migración v1 → v2 — ${ESCRIBIR ? 'ESCRITURA' : 'simulación (no se ha escrito nada)'}`, '', `Fecha: ${new Date().toISOString()}`);
  const hogares = (await docs(db.collection('hogares'))).filter(h => !SOLO_HOGAR || h.id === SOLO_HOGAR);
  for (const h of hogares) await migrarHogar(h);
  fs.writeFileSync(INFORME, informe.join('\n') + '\n', 'utf8');
  console.log(`${ESCRIBIR ? 'Migración escrita' : 'Simulación completa (sin escribir)'}. Informe: ${INFORME}`);
  await admin.app().delete();
})().catch(e => { console.error('❌', e); process.exit(1); });
