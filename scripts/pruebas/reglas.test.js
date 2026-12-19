// Pruebas de firestore.rules contra el emulador de Firestore (reproducen las escrituras de la app v2).
//
// No usa dependencias del proyecto. Para ejecutarlas, en una carpeta temporal:
//   npm i firebase-tools@13 @firebase/rules-unit-testing@3 firebase@10
//   copiar aquí este archivo como test.js y las reglas como reglas.rules
//   echo '{"firestore":{"rules":"reglas.rules"},"emulators":{"firestore":{"port":8080},"ui":{"enabled":false}}}' > firebase.json
//   npx firebase emulators:exec --project palomar-reglas --only firestore "node test.js reglas.rules"
// Necesita Java (sirve el JDK de Android Studio). Las líneas PERMISSION_DENIED de la salida son las denegaciones esperadas.
const fs = require('fs');
const { initializeTestEnvironment, assertSucceeds, assertFails } = require('@firebase/rules-unit-testing');
const firebase = require('firebase/compat/app');

const H = 'hogar1';
const ahora = () => firebase.firestore.FieldValue.serverTimestamp();
const futuro = () => firebase.firestore.Timestamp.fromMillis(Date.now() + 48 * 3600e3);
const pasado = () => firebase.firestore.Timestamp.fromMillis(Date.now() - 3600e3);

let ok = 0, mal = 0;
async function caso(nombre, debe, promesa) {
  try {
    await (debe ? assertSucceeds(promesa) : assertFails(promesa));
    ok++; console.log(`  ✓ ${nombre}`);
  } catch (e) {
    mal++; console.log(`  ✗ ${nombre} — esperaba ${debe ? 'PERMITIR' : 'DENEGAR'}: ${e.message.split('\n')[0]}`);
  }
}

(async () => {
  const env = await initializeTestEnvironment({
    projectId: 'palomar-reglas',
    firestore: { rules: fs.readFileSync(process.argv[2], 'utf8'), host: '127.0.0.1', port: 8080 },
  });

  // Estado inicial (sin reglas): hogar con dueño juan (admin), laura (admin), mario (member).
  await env.withSecurityRulesDisabled(async c => {
    const db = c.firestore();
    await db.doc(`hogares/${H}`).set({ nombre: 'El Palomar', ownerId: 'juan' });
    await db.doc(`hogares/${H}/members/juan`).set({ role: 'admin' });
    await db.doc(`hogares/${H}/members/laura`).set({ role: 'admin' });
    await db.doc(`hogares/${H}/members/mario`).set({ role: 'member' });
    await db.doc(`hogares/${H}/compra/viejo`).set({ name: 'v1' });
    await db.doc(`hogares/${H}/recetario/r1`).set({ nombre: 'Puchero', momento: 'cena', ingredientes: [], miniatura: 'x'.repeat(100) });
    await db.doc('productos-temporada/ajo').set({ nombre: 'Ajo' });
    await db.doc('invitaciones/VIEJO2').set({ hogarId: H, creadoPor: 'juan', caduca: pasado() });
  });
  const como = uid => env.authenticatedContext(uid).firestore();
  const anonimo = env.unauthenticatedContext().firestore();
  const juan = como('juan'), laura = como('laura'), mario = como('mario'), extrano = como('extrano'), nuevo = como('nuevo');

  console.log('Perfiles');
  await caso('crear mi perfil', true, nuevo.doc('users/nuevo').set({ displayName: 'Nuevo', email: 'n@x' }));
  await caso('cambiar el perfil de otro', false, nuevo.doc('users/juan').set({ displayName: 'X' }, { merge: true }));
  await caso('sin sesión no se lee nada', false, anonimo.doc('users/juan').get());
  await caso('temporada: leer', true, mario.doc('productos-temporada/ajo').get());
  await caso('temporada: escribir', false, juan.doc('productos-temporada/ajo').set({ nombre: 'X' }));

  console.log('Crear hogar (como HogarRepository.crearHogar)');
  await caso('crear el hogar', true, nuevo.doc('hogares/nuevoH').set({ nombre: 'Casa nueva', ownerId: 'nuevo', createdAt: ahora() }));
  await caso('añadirse como admin siendo dueño', true, nuevo.doc('hogares/nuevoH/members/nuevo').set({ role: 'admin', joinedAt: ahora() }));
  const b = nuevo.batch();
  ['frescos', 'varios'].forEach((id, i) => b.set(nuevo.doc(`hogares/nuevoH/secciones/${id}`), { nombre: id, icono: id, orden: i, creado: ahora() }));
  await caso('secciones por defecto (batch)', true, b.commit());
  await caso('activar hogar en mi perfil', true, nuevo.doc('users/nuevo').set({ activeHogarId: 'nuevoH', hogarIds: firebase.firestore.FieldValue.arrayUnion('nuevoH') }, { merge: true }));
  await caso('crear hogar a nombre de otro', false, extrano.doc('hogares/otro').set({ nombre: 'X', ownerId: 'juan' }));
  await caso('hacerse admin de un hogar ajeno', false, extrano.doc(`hogares/${H}/members/extrano`).set({ role: 'admin' }));

  console.log('Invitaciones');
  await caso('admin crea código', true, laura.doc('invitaciones/ABC234').set({ hogarId: H, creadoPor: 'laura', caduca: futuro() }));
  await caso('miembro normal no crea código', false, mario.doc('invitaciones/MAR234').set({ hogarId: H, creadoPor: 'mario', caduca: futuro() }));
  await caso('código con formato raro', false, laura.doc('invitaciones/abc').set({ hogarId: H, creadoPor: 'laura', caduca: futuro() }));
  await caso('admin lista los códigos de su hogar', true, laura.collection('invitaciones').where('hogarId', '==', H).get());
  await caso('extraño lee un código concreto', true, extrano.doc('invitaciones/ABC234').get());
  await caso('extraño lista códigos', false, extrano.collection('invitaciones').where('hogarId', '==', H).get());

  console.log('Unirse con código (como HogarRepository.unirse)');
  await caso('código caducado', false, extrano.doc(`hogares/${H}/members/extrano`).set({ role: 'member', joinedAt: ahora(), codigo: 'VIEJO2' }, { merge: true }));
  await caso('código inexistente', false, extrano.doc(`hogares/${H}/members/extrano`).set({ role: 'member', joinedAt: ahora(), codigo: 'NOEXIS' }, { merge: true }));
  await caso('sin código', false, extrano.doc(`hogares/${H}/members/extrano`).set({ role: 'member', joinedAt: ahora() }, { merge: true }));
  await caso('código válido pero pidiendo admin', false, extrano.doc(`hogares/${H}/members/extrano`).set({ role: 'admin', joinedAt: ahora(), codigo: 'ABC234' }, { merge: true }));
  await caso('extraño aún no lee la compra', false, extrano.collection(`hogares/${H}/lista`).get());
  await caso('código válido', true, extrano.doc(`hogares/${H}/members/extrano`).set({ role: 'member', joinedAt: ahora(), codigo: 'ABC234' }, { merge: true }));
  await caso('ya unido, lee el hogar', true, extrano.doc(`hogares/${H}`).get());
  await caso('admin anula el código', true, laura.doc('invitaciones/ABC234').delete());

  console.log('Compra');
  const item = { nombre: 'Leche', productoId: 'leche', seccionId: 'lacteos', unidades: 1, cogido: false, anadidoPor: 'mario', creado: ahora() };
  await caso('añadir a la lista', true, mario.doc(`hogares/${H}/lista/i1`).set(item));
  await caso('marcar cogido', true, mario.doc(`hogares/${H}/lista/i1`).update({ cogido: true }));
  await caso('unidades 0', false, mario.doc(`hogares/${H}/lista/i1`).update({ unidades: 0 }));
  await caso('quitar lo cogido (batch delete)', true, (() => { const bb = mario.batch(); bb.delete(mario.doc(`hogares/${H}/lista/i1`)); return bb.commit(); })());
  await caso('crear producto del catálogo', true, mario.doc(`hogares/${H}/catalogo/leche`).set({ nombre: 'Leche', nombreNorm: 'leche', seccionId: 'lacteos', creado: ahora() }, { merge: true }));
  await caso('renombrar producto', true, mario.doc(`hogares/${H}/catalogo/leche`).update({ nombre: 'Leche entera', nombreNorm: 'leche entera' }));
  await caso('crear sección', true, mario.doc(`hogares/${H}/secciones/nueva`).set({ nombre: 'Nueva', icono: 'varios', orden: 10 }));
  await caso('renombrar sección', true, mario.doc(`hogares/${H}/secciones/nueva`).update({ nombre: 'Otra' }));
  await caso('sección sin nombre', false, mario.doc(`hogares/${H}/secciones/nueva`).update({ nombre: '' }));
  await caso('borrar sección', true, mario.doc(`hogares/${H}/secciones/nueva`).delete());
  await caso('extraño a otro hogar: leer lista', false, extrano.collection('hogares/nuevoH/lista').get());

  console.log('Recetas y menú');
  await caso('receta nueva', true, mario.doc(`hogares/${H}/recetario/r2`).set({ nombre: 'Lentejas', enlace: '', momento: 'almuerzo', ingredientes: [{ nombre: 'Lentejas', cantidad: '', productoId: null }], creadoPor: 'mario', creado: ahora(), tieneFoto: false, miniatura: null }, { merge: true }));
  await caso('receta con momento raro', false, mario.doc(`hogares/${H}/recetario/r3`).set({ nombre: 'X', momento: 'desayuno', ingredientes: [] }));
  await caso('contar uso (increment)', true, mario.doc(`hogares/${H}/recetario/r1`).update({ usosCena: firebase.firestore.FieldValue.increment(1) }));
  await caso('foto + miniatura (batch)', true, (() => { const bb = mario.batch(); bb.set(mario.doc(`hogares/${H}/fotos/r2`), { datos: 'x'.repeat(500000), mime: 'image/jpeg' }); bb.update(mario.doc(`hogares/${H}/recetario/r2`), { miniatura: 'y'.repeat(20000), tieneFoto: true }); return bb.commit(); })());
  await caso('foto de más de 1 MB', false, mario.doc(`hogares/${H}/fotos/r2`).set({ datos: 'x'.repeat(1000001) }));
  await caso('borrar receta', true, mario.doc(`hogares/${H}/recetario/r2`).delete());
  await caso('menú: poner receta', true, mario.doc(`hogares/${H}/menu/2026-12-16`).set({ comida: { tipo: 'receta', recetaId: 'r1', texto: '' }, actualizadoPor: 'mario', actualizado: ahora() }, { merge: true }));
  await caso('menú: vaciar hueco', true, mario.doc(`hogares/${H}/menu/2026-12-16`).set({ comida: null, actualizadoPor: 'mario', actualizado: ahora() }, { merge: true }));
  await caso('menú: tipo raro', false, mario.doc(`hogares/${H}/menu/2026-12-17`).set({ cena: { tipo: 'pizza' } }, { merge: true }));
  await caso('menú: id que no es fecha', false, mario.doc(`hogares/${H}/menu/hoy`).set({ cena: null }));

  console.log('Colecciones de la v1');
  await caso('leer compra v1', false, juan.collection(`hogares/${H}/compra`).get());

  console.log('Bebé');
  const ts = () => firebase.firestore.Timestamp.now();
  const ajeno = como('ajeno');
  await caso('admin enciende la sección', true, laura.doc(`hogares/${H}`).update({ bebe: { activo: true, nombre: 'Lucía', nacimiento: '2026-06-10', ml: false } }));
  await caso('admin la configura sin nombre ni fecha', true, laura.doc(`hogares/${H}`).update({ bebe: { activo: true, nombre: null, nacimiento: null, ml: true } }));
  await caso('miembro normal no la enciende', false, mario.doc(`hogares/${H}`).update({ bebe: { activo: true, ml: false } }));
  await caso('fecha con formato raro', false, laura.doc(`hogares/${H}`).update({ bebe: { activo: true, nacimiento: '10/06/2026', ml: false } }));
  await caso('campo desconocido en bebe', false, laura.doc(`hogares/${H}`).update({ bebe: { activo: true, ml: false, otro: 1 } }));
  await caso('miembro apunta una toma', true, mario.doc(`hogares/${H}/bebeTomas/t1`).set({ hora: ts(), uid: 'mario', quien: 'Mario', ml: null }));
  await caso('toma con ml', true, mario.doc(`hogares/${H}/bebeTomas/t2`).set({ hora: ts(), uid: 'mario', quien: 'Mario', ml: 120 }));
  await caso('otro miembro corrige la hora', true, juan.doc(`hogares/${H}/bebeTomas/t1`).update({ hora: ts() }));
  await caso('toma sin hora', false, mario.doc(`hogares/${H}/bebeTomas/t3`).set({ uid: 'mario', quien: 'Mario' }));
  await caso('toma con ml absurdos', false, mario.doc(`hogares/${H}/bebeTomas/t3`).set({ hora: ts(), uid: 'mario', quien: 'Mario', ml: 5000 }));
  await caso('ajeno no lee las tomas', false, ajeno.collection(`hogares/${H}/bebeTomas`).get());
  await caso('borrar una toma', true, juan.doc(`hogares/${H}/bebeTomas/t2`).delete());
  await caso('se duerme', true, laura.doc(`hogares/${H}/bebeSueno/s1`).set({ inicio: ts(), fin: null, uid: 'laura', quien: 'Laura' }));
  await caso('se despierta', true, juan.doc(`hogares/${H}/bebeSueno/s1`).update({ fin: ts() }));
  await caso('sueño con fin de texto', false, laura.doc(`hogares/${H}/bebeSueno/s2`).set({ inicio: ts(), fin: 'luego', uid: 'laura', quien: 'Laura' }));
  await caso('alimento probado', true, laura.doc(`hogares/${H}/bebeAlimentos/huevo`).set({ nombre: 'Huevo', nombreNorm: 'huevo', alergeno: true, pruebas: [{ id: 'a', fecha: '2026-12-19', cara: 'alegre', reaccion: false, nota: null }], creado: ahora() }));
  await caso('alimento por probar', true, mario.doc(`hogares/${H}/bebeAlimentos/mango`).set({ nombre: 'Mango', nombreNorm: 'mango', alergeno: false, pruebas: [] }));
  await caso('alimento sin nombre', false, mario.doc(`hogares/${H}/bebeAlimentos/x`).set({ nombre: '', nombreNorm: '', alergeno: false, pruebas: [] }));
  await caso('ajeno no escribe alimentos', false, ajeno.doc(`hogares/${H}/bebeAlimentos/y`).set({ nombre: 'Pera', nombreNorm: 'pera', alergeno: false, pruebas: [] }));

  console.log('Ajustes');
  await caso('admin renombra el hogar', true, laura.doc(`hogares/${H}`).update({ nombre: 'El Palomar 2' }));
  await caso('miembro no renombra el hogar', false, mario.doc(`hogares/${H}`).update({ nombre: 'Mío' }));
  await caso('admin no cambia el dueño', false, laura.doc(`hogares/${H}`).update({ ownerId: 'laura' }));
  await caso('admin cambia el inicio de semana', true, laura.doc(`hogares/${H}`).update({ semana: { dia: 1, franja: 'cena' } }));
  await caso('miembro no cambia el inicio de semana', false, mario.doc(`hogares/${H}`).update({ semana: { dia: 3, franja: 'comida' } }));
  await caso('inicio de semana con día 8', false, laura.doc(`hogares/${H}`).update({ semana: { dia: 8, franja: 'cena' } }));
  await caso('inicio de semana con franja rara', false, laura.doc(`hogares/${H}`).update({ semana: { dia: 2, franja: 'merienda' } }));
  await caso('inicio de semana con campos de más', false, laura.doc(`hogares/${H}`).update({ semana: { dia: 2, franja: 'cena', x: 1 } }));
  await caso('admin vuelve a martes cena', true, laura.doc(`hogares/${H}`).update({ semana: { dia: 2, franja: 'cena' } }));
  await caso('miembro no expulsa a otro', false, mario.doc(`hogares/${H}/members/extrano`).delete());
  await caso('admin expulsa', true, laura.doc(`hogares/${H}/members/extrano`).delete());
  await caso('salir del hogar: borrar mi membresía', true, mario.doc(`hogares/${H}/members/mario`).delete());
  await caso('salir del hogar: quitarlo de mi perfil', true, mario.doc('users/mario').set({ hogarIds: firebase.firestore.FieldValue.arrayRemove(H), activeHogarId: null }, { merge: true }));
  await caso('fuera ya no lee la compra', false, mario.collection(`hogares/${H}/lista`).get());

  console.log('Borrar cuenta (como CuentaRepository.borrarCuenta)');
  await caso('borrar el perfil de otro', false, mario.doc('users/juan').delete());
  await caso('borrar mi perfil', true, mario.doc('users/mario').delete());
  await caso('admin que no es dueño no traspasa el hogar', false, laura.doc(`hogares/${H}`).update({ ownerId: 'laura' }));
  await caso('dueño no traspasa a alguien de fuera', false, juan.doc(`hogares/${H}`).update({ ownerId: 'extrano' }));
  await caso('dueño traspasa el hogar a laura', true, juan.doc(`hogares/${H}`).update({ ownerId: 'laura' }));
  await caso('el antiguo dueño sale', true, juan.doc(`hogares/${H}/members/juan`).delete());
  await caso('laura (nueva dueña) gestiona el hogar', true, laura.doc(`hogares/${H}`).update({ nombre: 'El Palomar' }));
  // Único miembro: borra los datos mientras es miembro, luego su membresía y el hogar.
  await caso('único miembro borra sus secciones', true, (() => { const bb = nuevo.batch(); ['frescos', 'varios'].forEach(id => bb.delete(nuevo.doc(`hogares/nuevoH/secciones/${id}`))); return bb.commit(); })());
  await caso('único miembro sale', true, nuevo.doc('hogares/nuevoH/members/nuevo').delete());
  await caso('el dueño borra el hogar ya vacío', true, nuevo.doc('hogares/nuevoH').delete());
  await caso('nadie borra un hogar ajeno', false, mario.doc(`hogares/${H}`).delete());

  await env.cleanup();
  console.log(`\n${ok} correctos, ${mal} fallos`);
  process.exit(mal ? 1 : 0);
})().catch(e => { console.error(e); process.exit(2); });
