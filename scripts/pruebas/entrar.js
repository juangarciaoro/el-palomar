#!/usr/bin/env node
'use strict';
/**
 * Entrada de pruebas en la app (solo builds debug), sin cuenta de Google.
 *
 * Crea (si no existen) dos usuarios de prueba en Firebase y abre la app en el emulador/móvil
 * conectado por adb, ya autenticada con uno de ellos:
 *   - pruebas   → «Pruebas», admin de El Palomar (ver datos reales, invitar…)
 *   - pruebas2  → «Pruebas 2», sin hogar (probar unirse con código)
 *
 * Uso:
 *   node scripts/pruebas/entrar.js              → entra como «Pruebas»
 *   node scripts/pruebas/entrar.js pruebas2     → entra como «Pruebas 2»
 *   node scripts/pruebas/entrar.js --quitar     → borra los usuarios de prueba y sus membresías
 */

const admin = require('firebase-admin');
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const SA = path.join(__dirname, '..', '..', 'el-palomar-abed2-firebase-adminsdk-fbsvc-f2ea8d5793.json');
admin.initializeApp({ credential: admin.credential.cert(JSON.parse(fs.readFileSync(SA, 'utf8'))) });
const db = admin.firestore();

const EL_PALOMAR = 'EKqhsEqx4UlHPVSOACLb';
const USUARIOS = {
  pruebas: { uid: 'pruebas-v2', nombre: 'Pruebas', email: 'pruebas@elpalomar.test', hogar: EL_PALOMAR, rol: 'admin' },
  pruebas2: { uid: 'pruebas2-v2', nombre: 'Pruebas 2', email: 'pruebas2@elpalomar.test', hogar: null },
};
const PAQUETE = 'com.juangarciaoro.elpalomar';
const ADB = process.env.ADB || path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk', 'platform-tools', 'adb.exe');

async function preparar(u) {
  try { await admin.auth().getUser(u.uid); }
  catch { await admin.auth().createUser({ uid: u.uid, displayName: u.nombre, email: u.email }); }

  const perfil = db.collection('users').doc(u.uid);
  if (!(await perfil.get()).exists) {
    await perfil.set({
      displayName: u.nombre, email: u.email, photoURL: '', createdAt: new Date().toISOString(),
      ...(u.hogar ? { activeHogarId: u.hogar, hogarIds: [u.hogar] } : {}),
    });
  }
  if (u.hogar) {
    await db.collection('hogares').doc(u.hogar).collection('members').doc(u.uid)
      .set({ role: u.rol, joinedAt: admin.firestore.FieldValue.serverTimestamp() }, { merge: true });
  }
}

async function quitar() {
  for (const u of Object.values(USUARIOS)) {
    const perfil = await db.collection('users').doc(u.uid).get();
    const hogares = new Set([...(perfil.data()?.hogarIds || []), EL_PALOMAR]);
    for (const h of hogares) await db.collection('hogares').doc(h).collection('members').doc(u.uid).delete();
    await perfil.ref.delete();
    await admin.auth().deleteUser(u.uid).catch(() => {});
    console.log(`Quitado ${u.nombre} (${u.uid})`);
  }
}

(async () => {
  if (process.argv.includes('--quitar')) return quitar();
  const clave = process.argv[2] || 'pruebas';
  const u = USUARIOS[clave];
  if (!u) throw new Error(`Usuario desconocido «${clave}». Opciones: ${Object.keys(USUARIOS).join(', ')}`);

  await preparar(u);
  const token = await admin.auth().createCustomToken(u.uid);
  execFileSync(ADB, ['shell', 'am', 'start', '-n', `${PAQUETE}/.MainActivity`, '--es', 'tokenPruebas', token], { stdio: 'inherit' });
  console.log(`Abriendo la app como «${u.nombre}» (${u.uid}).`);
})()
  .then(() => admin.app().delete())
  .catch(e => { console.error('❌', e.message); process.exit(1); });
