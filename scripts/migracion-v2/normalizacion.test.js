'use strict';
// Pruebas de normalizacion.js. Ejecutar: node scripts/migracion-v2/normalizacion.test.js
const assert = require('assert');
const n = require('./normalizacion');

const casos = [
  () => assert.strictEqual(n.limpiar('Lechuga 🥬'), 'Lechuga'),
  () => assert.strictEqual(n.limpiar('Mayonesa 🫙⚪'), 'Mayonesa'),
  () => assert.strictEqual(n.limpiar('🍶​ Bebida'), 'Bebida'),
  () => assert.strictEqual(n.clave('Brócoli'), n.clave('Brocoli')),
  () => assert.strictEqual(n.clave('Berenjenas'), n.clave('berenjena')),
  () => assert.strictEqual(n.clave('Huevos'), n.clave('Huevo')),
  () => assert.strictEqual(n.clave('Tomates'), n.clave('tomate')),
  () => assert.strictEqual(n.clave('Limones'), n.clave('Limón')),
  () => assert.strictEqual(n.clave('Bollos pan pa mojar pil pil 🥖'), n.clave('Bollo pan pa mojar pil pil')),
  () => assert.notStrictEqual(n.clave('Pasas'), n.clave('Pasta')),
  () => assert.strictEqual(n.slug('Cebolla roja'), 'cebolla-roja'),
  () => assert.deepStrictEqual(n.separarCantidad('250g harina'), { nombre: 'Harina', cantidad: '250 g' }),
  () => assert.deepStrictEqual(n.separarCantidad('50 g Maizena'), { nombre: 'Maizena', cantidad: '50 g' }),
  () => assert.deepStrictEqual(n.separarCantidad('130g aceite girasol'), { nombre: 'Aceite girasol', cantidad: '130 g' }),
  () => assert.deepStrictEqual(n.separarCantidad('Limones 2 🍋'), { nombre: 'Limones', cantidad: '2' }),
  () => assert.deepStrictEqual(n.separarCantidad('cebolla'), { nombre: 'Cebolla', cantidad: '' }),
  () => assert.strictEqual(n.iconoSeccion('🥩 Carnicería'), 'carne'),
  () => assert.strictEqual(n.iconoSeccion('👢 Alvaro'), 'varios'),
  () => assert.strictEqual(n.clave('Caldo de pescado'), n.clave('Caldo pescado')),
  () => assert.strictEqual(n.clave('Pimientos de piquillo'), n.clave('Pimientos del piquillo')),
  () => assert.strictEqual(n.clave('Harina de repostería'), n.clave('Harina reposteria')),
  () => assert.strictEqual(n.distancia('tortilla y tomate alilnado', 'tortilla y tomate alinado'), 1),
  () => assert.ok(n.esFueraDeCasa('FUERA')),
  () => assert.ok(n.esFueraDeCasa('Venta el conejo')),
  () => assert.ok(n.esFueraDeCasa('Casa foquis')),
  () => assert.ok(n.esFueraDeCasa('Pas de Laura')),
  () => assert.ok(n.esFueraDeCasa('Cocido del pa de laura')),
  () => assert.ok(n.esFueraDeCasa('Cumple nacho')),
  () => assert.ok(n.esFueraDeCasa('Cocido pa Laura')),
  () => assert.ok(!n.esFueraDeCasa('Papas aliñás')),
  () => assert.ok(!n.esFueraDeCasa('Pasta con pesto')),
  () => assert.ok(n.esFueraDeCasa('Comida de navidad')),
  () => assert.ok(!n.esFueraDeCasa('Pasta boloñesa')),
  () => assert.ok(!n.esFueraDeCasa('Tortilla francesa')),
  () => assert.ok(!n.esFueraDeCasa('Filetes y taza de puchero')),
];

let fallos = 0;
casos.forEach((c, i) => { try { c(); } catch (e) { fallos++; console.error(`✗ caso ${i}: ${e.message}`); } });
console.log(fallos ? `${fallos} fallo(s)` : `✓ ${casos.length} casos correctos`);
process.exit(fallos ? 1 : 0);
