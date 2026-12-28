import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { after, before, beforeEach, describe, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  arrayUnion,
  collection,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocs,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  setLogLevel,
  Timestamp,
  where,
  writeBatch,
} from 'firebase/firestore';

const UID = 'ana';
const CREATED = Timestamp.fromMillis(1_700_000_000_000);
const LATER = Timestamp.fromMillis(1_700_000_100_000);

let env;
let db;

const googleToken = { firebase: { sign_in_provider: 'google.com', identities: { 'google.com': ['1'] } } };
const guestToken = { firebase: { sign_in_provider: 'anonymous', identities: {} } };

const asGoogle = (uid) => env.authenticatedContext(uid, googleToken).firestore();
const asGuest = (uid) => env.authenticatedContext(uid, guestToken).firestore();

const wordRef = (firestore, uid = UID, id = 'w1') => doc(firestore, `users/${uid}/words/${id}`);
const languageRef = (firestore, uid = UID, code = 'de') => doc(firestore, `users/${uid}/languages/${code}`);

const review = (id = randomUUID()) => ({ id, rating: 'GOOD', at: CREATED, mode: 'SURVIVAL' });

const word = (changes = {}) => ({
  languageCode: 'de',
  term: 'Umweg',
  translation: 'rodeo',
  partOfSpeech: 'NOUN',
  createdAt: CREATED,
  updatedAt: CREATED,
  deletedAt: null,
  syncedAt: serverTimestamp(),
  deviceId: 'movil',
  revision: 'r1',
  baseRevision: null,
  reviews: [],
  ...changes,
});

const tombstone = (changes = {}) =>
  word({ term: '', translation: '', partOfSpeech: null, deletedAt: LATER, updatedAt: LATER, reviews: [], ...changes });

const language = (changes = {}) => ({
  addedAt: CREATED,
  updatedAt: CREATED,
  syncedAt: serverTimestamp(),
  deviceId: 'movil',
  ...changes,
});

/** Lo que manda la app al cambiar una palabra: un `set` con `merge`. */
const update = (changes, base = 'r1', revision = 'r2') =>
  setDoc(
    wordRef(db),
    { syncedAt: serverTimestamp(), deviceId: 'movil', revision, baseRevision: base, ...changes },
    { merge: true },
  );

before(async () => {
  setLogLevel('silent'); // Los rechazos esperados llenarían la salida.
  env = await initializeTestEnvironment({
    projectId: 'demo-translateme',
    firestore: { rules: await readFile(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});

beforeEach(async () => {
  await env.clearFirestore();
  db = asGoogle(UID);
});

after(() => env?.cleanup());

describe('R1 cada usuario, solo sus datos', () => {
  beforeEach(async () => {
    await assertSucceeds(setDoc(wordRef(db), word()));
    await assertSucceeds(setDoc(languageRef(db), language()));
  });

  test('R1 con cuenta de Google se leen los datos propios', async () => {
    await assertSucceeds(getDoc(wordRef(db)));
    await assertSucceeds(getDocs(collection(db, `users/${UID}/words`)));
    await assertSucceeds(getDoc(languageRef(db)));
    await assertSucceeds(getDocs(collection(db, `users/${UID}/languages`)));
  });

  const intruders = {
    'otro usuario de Google': () => asGoogle('luis'),
    'un invitado, también con su propio uid': () => asGuest(UID),
    'alguien sin sesión': () => env.unauthenticatedContext().firestore(),
  };
  for (const [who, connect] of Object.entries(intruders)) {
    test(`R1 ${who} no lee ni escribe`, async () => {
      const other = connect();
      await assertFails(getDoc(wordRef(other)));
      await assertFails(getDocs(collection(other, `users/${UID}/words`)));
      await assertFails(getDoc(languageRef(other)));
      await assertFails(getDocs(collection(other, `users/${UID}/languages`)));
      await assertFails(setDoc(wordRef(other, UID, 'w2'), word()));
      await assertFails(setDoc(wordRef(other), word({ revision: 'r2', baseRevision: 'r1' })));
      await assertFails(setDoc(languageRef(other, UID, 'fr'), language()));
      await assertFails(setDoc(languageRef(other), language()));
      await assertFails(deleteDoc(wordRef(other)));
    });
  }

  test('R1 nadie borra físicamente ni usa otras rutas', async () => {
    await assertFails(deleteDoc(wordRef(db)));
    await assertFails(deleteDoc(languageRef(db)));
    await assertFails(setDoc(doc(db, `users/${UID}`), { name: 'x' }));
    await assertFails(getDoc(doc(db, 'otra/cosa')));
  });
});

describe('R2 borrados y revisiones', () => {
  test('R2 un tombstone no vuelve a ser palabra ni admite repasos', async () => {
    await assertSucceeds(setDoc(wordRef(db), word({ reviews: [review()] })));
    await assertSucceeds(setDoc(wordRef(db), tombstone({ revision: 'r2', baseRevision: 'r1' })));

    await assertFails(setDoc(wordRef(db), word({ revision: 'r3', baseRevision: 'r2' })));
    await assertFails(update({ reviews: arrayUnion(review()) }, 'r2', 'r3'));
  });

  test('R2 un borrado con texto o repasos se rechaza', async () => {
    await assertSucceeds(setDoc(wordRef(db), word()));
    const next = { revision: 'r2', baseRevision: 'r1' };

    await assertFails(setDoc(wordRef(db), tombstone({ ...next, term: 'Umweg' })));
    await assertFails(setDoc(wordRef(db), tombstone({ ...next, reviews: [review()] })));
  });

  test('R2b una baseRevision que no es la vigente se rechaza', async () => {
    await assertSucceeds(setDoc(wordRef(db), word()));
    await assertSucceeds(update({ term: 'Weg' }, 'r1', 'r2'));

    await assertFails(update({ term: 'Straße' }, 'r1', 'r3'));
    await assertFails(update({ term: 'Straße' }, null, 'r3'));
    await assertFails(setDoc(wordRef(db, UID, 'w2'), word({ baseRevision: 'r0' })));
  });

  test('R2c reenviar la misma revisión se acepta', async () => {
    await assertSucceeds(setDoc(wordRef(db), word()));
    await assertSucceeds(setDoc(wordRef(db), word()));

    await assertSucceeds(update({ term: 'Weg' }));
    await assertSucceeds(update({ term: 'Weg' }));
  });
});

describe('R3 campos protegidos', () => {
  const [first, second] = [review('a'), review('b')];

  beforeEach(() => assertSucceeds(setDoc(wordRef(db), word({ reviews: [first, second] }))));

  test('R3 una edición normal se acepta', () => assertSucceeds(update({ term: 'Weg', updatedAt: LATER })));

  const rejected = {
    'quitar un repaso': { reviews: [first] },
    'cambiar un repaso por otro': { reviews: [first, review('c')] },
    'modificar un repaso': { reviews: [first, { ...second, rating: 'AGAIN' }] },
    'cambiar languageCode': { languageCode: 'fr' },
    'cambiar createdAt': { createdAt: LATER },
    'falsear syncedAt': { syncedAt: LATER },
    'añadir un campo': { extra: 1 },
    'quitar un campo': { partOfSpeech: deleteField() },
    'un texto de más de 100 caracteres': { term: 'a'.repeat(101) },
    'un texto vacío': { translation: '' },
    'una categoría desconocida': { partOfSpeech: 'OTRA' },
  };
  for (const [what, changes] of Object.entries(rejected)) {
    test(`R3 ${what} se rechaza`, () => assertFails(update(changes)));
  }

  test('R3 en un idioma, falsear syncedAt o cambiar sus campos se rechaza', async () => {
    await assertSucceeds(setDoc(languageRef(db), language()));
    await assertSucceeds(setDoc(languageRef(db), language({ updatedAt: LATER })));

    await assertFails(setDoc(languageRef(db), language({ syncedAt: LATER })));
    await assertFails(setDoc(languageRef(db), language({ extra: 1 })));
    await assertFails(setDoc(languageRef(db), { updatedAt: LATER, syncedAt: serverTimestamp(), deviceId: 'movil' }));
  });
});

test('R4 repetir un arrayUnion con los mismos repasos no los duplica', async () => {
  const [first, second] = [review(), review()];
  await assertSucceeds(setDoc(wordRef(db), word({ reviews: [first] })));

  await assertSucceeds(update({ reviews: arrayUnion(first, second) }));
  await assertSucceeds(update({ reviews: arrayUnion(first, second) }));
  await assertSucceeds(update({ reviews: arrayUnion(second) }, 'r2', 'r3'));

  const saved = (await getDoc(wordRef(db))).data();
  assert.deepEqual(saved.reviews.map((r) => r.id), [first.id, second.id]);
});

test('R5 un lote de 100 palabras con 50 repasos cada una se acepta', async () => {
  const ids = Array.from({ length: 100 }, (_, i) => `w${i}`);
  const reviews = () => Array.from({ length: 50 }, () => review());

  const creation = writeBatch(db);
  for (const id of ids) creation.set(wordRef(db, UID, id), word({ reviews: reviews() }));
  await assertSucceeds(creation.commit());

  // La actualización evalúa más condiciones que la creación.
  const change = writeBatch(db);
  for (const id of ids) {
    change.set(
      wordRef(db, UID, id),
      {
        syncedAt: serverTimestamp(),
        deviceId: 'movil',
        revision: 'r2',
        baseRevision: 'r1',
        reviews: arrayUnion(...reviews()),
      },
      { merge: true },
    );
  }
  await assertSucceeds(change.commit());

  const saved = await getDocs(collection(db, `users/${UID}/words`));
  assert.equal(saved.size, 100);
  assert.ok(saved.docs.every((d) => d.data().reviews.length === 100));
});

describe('R6 consulta de bajada', () => {
  for (const [name, build] of Object.entries({ words: word, languages: language })) {
    test(`R6 en ${name} trae lo nuevo de otros dispositivos y nunca lo propio`, async () => {
      const path = `users/${UID}/${name}`;
      await assertSucceeds(setDoc(doc(db, path, 'antiguo'), build({ deviceId: 'tablet' })));
      const cursor = (await getDoc(doc(db, path, 'antiguo'))).data().syncedAt;
      await assertSucceeds(setDoc(doc(db, path, 'ajeno1'), build({ deviceId: 'tablet' })));
      await assertSucceeds(setDoc(doc(db, path, 'propio'), build({ deviceId: 'movil' })));
      await assertSucceeds(setDoc(doc(db, path, 'ajeno2'), build({ deviceId: 'portatil' })));

      const news = await assertSucceeds(
        getDocs(
          query(
            collection(db, path),
            where('syncedAt', '>', cursor),
            where('deviceId', '!=', 'movil'),
            orderBy('syncedAt'),
          ),
        ),
      );
      assert.deepEqual(news.docs.map((d) => d.id), ['ajeno1', 'ajeno2']);
    });
  }

  // El emulador responde aunque falte el índice compuesto; en producción la consulta fallaría.
  test('R6 los índices declarados son los que necesita la app', async () => {
    const { indexes, fieldOverrides } = JSON.parse(
      await readFile(new URL('../firestore.indexes.json', import.meta.url), 'utf8'),
    );
    for (const name of ['words', 'languages']) {
      const composite = indexes.filter((i) => i.collectionGroup === name);
      assert.deepEqual(composite, [
        {
          collectionGroup: name,
          queryScope: 'COLLECTION',
          fields: [
            { fieldPath: 'syncedAt', order: 'ASCENDING' },
            { fieldPath: 'deviceId', order: 'ASCENDING' },
          ],
        },
      ]);
    }

    const indexed = ['languageCode', 'deletedAt', 'syncedAt'];
    for (const [name, build] of Object.entries({ words: word, languages: language })) {
      const excluded = fieldOverrides.filter((o) => o.collectionGroup === name);
      assert.ok(excluded.every((o) => o.indexes.length === 0));
      assert.deepEqual(
        excluded.map((o) => o.fieldPath).sort(),
        Object.keys(build()).filter((f) => !indexed.includes(f)).sort(),
      );
    }
  });
});
