// Genera el proyecto Android (Trusted Web Activity) de Tonada a partir de su manifiesto web.
// La APK abre https://camilo13.github.io/tonada/ dentro de Chrome, a pantalla completa y sin
// barra de dirección (eso lo autoriza /.well-known/assetlinks.json en camilo13.github.io).
// Uso: node generar.mjs <carpeta> — versión en NOMBRE_VERSION y CODIGO_VERSION.
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const { TwaManifest, TwaGenerator, ConsoleLog } = require('@bubblewrap/core');

const MANIFIESTO = 'https://camilo13.github.io/tonada/manifest.webmanifest';
const destino = process.argv[2] || 'proyecto';

const twa = await TwaManifest.fromWebManifest(MANIFIESTO);
twa.packageId = 'io.github.camilo13.tonada';
twa.name = 'Tonada';
twa.launcherName = 'Tonada';
twa.appVersionName = process.env.NOMBRE_VERSION || '1.2';
twa.appVersionCode = Number(process.env.CODIGO_VERSION || 1);
twa.signingKey = { path: 'tonada.p12', alias: 'tonada' };
twa.enableNotifications = false;
twa.fallbackType = 'customtabs';
twa.generatorApp = 'tonada';
// Barras del sistema del mismo negro de la app (Bubblewrap pone negro puro en algunas).
for (const campo of ['themeColorDark', 'navigationColor', 'navigationColorDark', 'navigationDividerColor', 'navigationDividerColorDark']) {
  twa[campo] = twa.themeColor;
}
// En la web «accept» admite extensiones (.mp3…), pero en Android cada valor tiene que ser un
// tipo MIME con «/»: uno inválido daña el manifiesto y la APK puede no instalarse.
for (const archivo of twa.shareTarget?.params?.files || []) {
  archivo.accept = archivo.accept.filter((tipo) => tipo.includes('/'));
}

const error = twa.validate();
if (error) throw new Error(error);
if (!twa.shareTarget) throw new Error('El manifiesto no trajo share_target: la APK no saldría en «Compartir».');

await new TwaGenerator().createTwaProject(destino, twa, new ConsoleLog('generar'));
await twa.saveToFile(`${destino}/twa-manifest.json`);
console.log(`Proyecto listo en ${destino}: ${twa.packageId} ${twa.appVersionName} (${twa.appVersionCode})`);
