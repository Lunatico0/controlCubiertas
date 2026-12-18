# ControlCubiertas / TireOps: instrucciones del proyecto

## 1. Entorno

- Repo raíz: `e:\Workspace\CodeByPittana\controlCubiertas` (Windows, PowerShell primario, Bash disponible).
- Producto: **TireOps** (el repo sigue llamándose `controlCubiertas` por historia).
- Tres repos: raíz (Electron, app Android en `mobile/` y release) y dos **submódulos** con repo propio:
  - `backend/` → `Lunatico0/ControlCubiertas-Backend`
  - `frontend/` → `Lunatico0/ControlCubiertas-Frontend`
- Ramas: trabajo diario en `feat/...`, integración en `develop`, `main` es la versión vigente / demo.

## 2. Git (CRÍTICO)

- **Antes de cada commit y push, switchear de cuenta**:
  ```bash
  gh auth switch --user Lunatico0
  ```
  `Patricio-Vela1` NO tiene permiso de push (da 403). Si tras el switch el push falla por credencial cacheada en Windows, correr `gh auth setup-git`.
- **Pushear el submódulo ANTES que el raíz.** Al revés, el raíz referencia commits que no existen en el remoto del submódulo.
- **`main` está protegida en los tres repos** (desde el 2026-08-27): sin push directo, sin force-push, sin borrado, y el check de CI tiene que estar verde. `enforce_admins` está prendido, así que la protección aplica también al dueño del repo. Promover un hito a `main` ahora es **por Pull Request**, y el orden sigue siendo el mismo: PR de cada submódulo primero, mergear, bumpear el raíz y recién ahí el PR del raíz.
  ```bash
  gh pr create --base main --head feat/01-foundations --fill   # por repo
  gh pr merge --merge --delete-branch=false                    # con el CI en verde
  ```
  El check requerido se llama `test` en los submódulos y `submodulos` en el raíz.
- **Conventional commits**, una línea. Nunca `Co-Authored-By` ni atribución AI.

## 3. Stack y comandos

| Capa | Stack |
|------|-------|
| Desktop | Electron 44 + electron-builder + electron-updater |
| Android | Capacitor 9 en `mobile/` (ver [docs/ANDROID.md](docs/ANDROID.md)) |
| Frontend | React 18, Vite 6, Tailwind 4, MUI 6, react-hook-form, react-router 7, recharts, Sentry |
| Backend | Node ESM, Express 4, Mongoose 8, Zod 4, JWT, Swagger, Sentry |
| DB | MongoDB Atlas, **DB por tenant** |
| Deploy | Backend en Vercel serverless (`api/index.js`), frontend web en Vercel, desktop por GitHub Releases |

```bash
# frontend (desde frontend/)
npm run dev            # Vite dev server
npm test               # vitest + jsdom + testing-library (config en vitest.config.js)
npm run test:watch     # vitest en watch
npm run build:web      # build web (Vercel)
npm run build:electron # build para Electron, sale a ../desktop/build

# backend (desde backend/)
npm run dev            # node --watch
npm test               # jest con --experimental-vm-modules (ESM)

# desktop (desde la raíz)
npm run build          # build-react + electron-builder

# Android (el APK se arma a mano, necesita el keystore)
powershell -File mobile/scripts/build-apk.ps1   # sale a mobile/dist/TireOps-X.Y.Z.apk
```

Setup: `.env` en `backend/` con `CONTROL_PLANE_URI` y `MONGO_URI`; `.env` en `frontend/` con `VITE_API_URL`. `VITE_SENTRY_DSN` es opcional (sin DSN, Sentry queda apagado). Verificar conectividad con `node scripts/check-env.js`.

Variables opcionales del backend (seguridad HTTP):

| Variable | Default | Qué hace |
|----------|---------|----------|
| `CORS_ORIGINS` | *(vacío)* | Lista de orígenes permitidos separados por coma. **Vacío = cualquier origen**, que es el comportamiento histórico. Setearla en Vercel es lo que cierra CORS, sin tocar código. Las requests SIN cabecera `Origin` pasan siempre: es el caso del desktop, que carga por `file://`. |
| `LOGIN_RATE_LIMIT` | `10` | Intentos de login FALLIDOS por ventana antes del 429. Los exitosos no consumen cupo. |
| `LOGIN_RATE_WINDOW_MS` | `900000` | Ventana del límite (15 min). |
| `CRON_SECRET` | *(vacío)* | Autentica el cron diario de purga de tenants demo. **Es ESTA y no `DEMO_PURGE_SECRET` la que hace funcionar el cron**: Vercel manda `Authorization: Bearer $CRON_SECRET` en sus invocaciones, pero sólo si la variable existe en el proyecto. Con sólo `DEMO_PURGE_SECRET` seteada, el cron llega sin credencial y se come un 401 en silencio. |

### CI y release

Los tres repos tienen `.github/workflows/ci.yml` (push a cualquier rama + PR, Node 22):

| Repo | Qué corre |
|------|-----------|
| frontend | check de case de imports → código muerto (`check:dead`) → lint → `npm test` → `build:web` → check de peso del bundle |
| backend | `npm test` (el suite es hermético, no necesita ningún secreto) |
| raíz | checkout recursivo (**falla si el raíz referencia un commit de submódulo no pusheado**) → build del renderer para Electron |

El raíz tiene además `.github/workflows/release.yml`: se dispara con un tag `X.Y.Z` (**sin `v`**), corre los tests de los dos submódulos como gate, verifica que el tag coincida con el `version` del raíz y del frontend, arma el instalador en un runner limpio y deja el release como **draft**, que se publica a mano después de escribir las notas. electron-builder corre con `--publish never` (subiendo él mismo el exe y el blockmap creaba DOS drafts por una race interna de la versión 26); el job `publish` crea UN solo release con los cuatro assets: exe, blockmap, `latest.yml` y `SHA256SUMS.txt`. `scripts/check-builder-config.cjs` falla en el CI si algún workflow vuelve a publicar con electron-builder. Disparado a mano desde Actions no publica nada: sólo deja esos cuatro archivos como artefacto. **El instalador sigue sin firmar** (requiere un certificado de código): el sha512 del `latest.yml` y el `SHA256SUMS.txt` dan integridad pero NO autenticidad.

Checks útiles a mano, desde `frontend/`:

```bash
npm run check:case    # imports con el case exacto del filesystem (el gotcha de UI/ vs common/)
npm run check:bundle  # peso de los chunks contra dist/ (requiere haber buildeado antes)
```

## 4. Reglas del repo

- **TDD estricto**: test primero, RED → GREEN. Sin excepción.
- **El suite de tests del backend es hermético.** Los archivos de test que tocan DB usan `mongodb-memory-server`; ninguno lee `MONGO_URI` ni `CONTROL_PLANE_URI`. Verificado el 2026-08-25 corriendo el suite completo con las dos variables apuntando a un host inexistente. Se puede correr entero sin miedo.
- **El frontend tiene tests desde el 2026-08-26**: vitest + jsdom + testing-library, en `frontend/src/tests/`. La config vive en `vitest.config.js` SEPARADA de `vite.config.js` a propósito: `vite build` no lee ese archivo, así que el build de producción nunca importa vitest. Los alias se heredan por `mergeConfig`, no hay que duplicarlos.
- Frontend: imports por alias (`@/`, `@components`, `@context`, `@constants`, `@utils`, `@hooks`, `@api`), nunca rutas relativas largas.
- **Un solo sistema de diseño** (desde el 2026-08-28): `components/common/` es donde vive TODO lo compartido. `@utils/tokens` (`tituloPantalla`, `button.lime`) más las variables CSS de `index.css` son la única fuente de verdad para colores, radios, espaciado y transiciones. No hay paleta alternativa.
- **GOTCHA de mayúsculas** (histórico, ya sin par vivo): existían `components/UI/Modal.jsx` y `components/common/Modal.jsx`, y un import con el case equivocado pasaba en Windows y **rompía el build de Vercel**. `UI/` se eliminó con la UI legacy, así que el par ya no existe, pero `npm run check:case` sigue en el CI para que no vuelva a aparecer.
- **GOTCHA de `ref` en componentes propios**: si un componente de input va a recibir `{...register(...)}` de react-hook-form, TIENE que estar envuelto en `forwardRef` y pasarle el `ref` al control. En React 18 `ref` no viaja dentro de props: sin eso, RHF no ve el campo y el formulario queda mudo en los dos sentidos (no lee lo tipeado ni se puebla con `reset()`), sin un solo error visible. Le pasó a `FloatingField` y se llevó puestos tres formularios, incluido el cambio de contraseña. Cubierto por `src/tests/FloatingField.test.jsx`.
- Backend: errores vía `utils/httpError.js`, controladores envueltos en `utils/asyncHandler.js`. No tirar `res.status().json()` a mano en controladores nuevos.
- `frontend/src/components/` sigue la convención `common/` para lo compartido. No duplicar componentes ya existentes ahí.

## 5. Áreas sensibles y comandos peligrosos

- Los **scripts** de `backend/scripts/` son lo peligroso, no los tests (ver punto siguiente).
- Los scripts de `backend/scripts/` (`seed-*`, `migrate-*`, `repair-*`, `sanitize-*`) **escriben en DBs reales**. Leer el script entero antes de ejecutarlo y confirmar contra qué tenant apunta.
- `desktop/build/` y `frontend/dist/` son **generados**. Editar la fuente, nunca el output.
- `.saas-roadmap/` está gitignoreada a propósito (planificación interna). No commitearla. Todas sus fases están hechas; el estado vigente y lo pendiente están en la sección "Estado del proyecto" del [README](README.md).
- Los logs, `tree.txt` y `example/` del backend están gitignoreados: no se versionan.
- En `mobile/dist/` queda sólo el APK de la versión vigente (está gitignoreado, los viejos se borran).
- [BUGS.md](BUGS.md) es el historial de bugs y cómo se cerraron (hoy no hay ninguno abierto). Consultarlo antes de "descubrir" un bug ya documentado.
- El sistema visual está en [ART-DIRECTION.md](ART-DIRECTION.md) (la lista negra la hacen cumplir tests).

## 6. Semántica no obvia del dominio

- **Multi-tenant con dos planos**:
  - *Control plane* ([backend/src/db/controlPlane.js](backend/src/db/controlPlane.js)): DB central con `Tenant` y `User`. Conexión propia e independiente.
  - *Data plane* ([backend/src/db/tenantConnections.js](backend/src/db/tenantConnections.js)): una conexión base al cluster y `useDb(dbName)` por tenant, todas multiplexadas sobre el MISMO pool. **La conexión viaja por request, NUNCA se guarda en un singleton de servicio.**
- **Estados de cubierta configurables por tenant** ([backend/src/utils/statuses.js](backend/src/utils/statuses.js)): la cubierta guarda el status **por nombre**, pero la lógica depende del **rol** (`initial`, `stock`, `recap`, `discard`), resuelto por lookup en runtime. Invariantes: exactamente un `initial` y un `discard`; `recap` es opcional. Nunca hardcodear nombres de estado en lógica de negocio.
- **Máscara y separador de patente configurables por tenant** ([backend/src/utils/plate.js](backend/src/utils/plate.js)).
- **No hay back-ref automática en Mongoose** entre `tire` y `vehicle.tires[]`. Al desasignar o borrar una cubierta hay que mantener **los dos lados a mano** (ver Bug 3 en BUGS.md).
- **Serverless**: el cold start de Atlas genera races. Tanto `controlPlane` como `tenantConnections` tienen mitigaciones específicas (promesa compartida, `.catch` en la conexión base). No "simplificarlas".
- **La impresión NO gatea la acción, y no puede hacerlo.** La web no informa si el comprobante se imprimió: `window.print()` no devuelve resultado, `onafterprint` dispara igual al cancelar y el `beforeunload` de la ventana llega en los dos casos. Por eso [usePrintEngine.js](frontend/src/hooks/usePrintEngine.js) resuelve `{ dispatched: true }` y nunca un booleano "impreso", y la UI dice "enviado a impresión", jamás "impreso". El movimiento se persiste primero (además, el número de comprobante lo reserva el backend DENTRO de la mutación; pedirlo antes es lo que quemaba correlativos) y la impresión es un efecto posterior. Es opcional por tenant vía `autoPrint` (default `true`), configurable en Empresa. No reintroducir mensajes ni reglas que afirmen que algo se imprimió.
- **Demo de producto: tenant EFÍMERO por visitante** ([backend/src/services/demo.service.js](backend/src/services/demo.service.js)). El tenant marcado `isDemoTemplate` (Andes Cargo) es una PLANTILLA: nadie entra a su base. Al loguearse con sus credenciales, el login clona un tenant descartable (`tenant_demo_<hex>`, con `demoOf` + `demoExpiresAt` a 48 hs), copia config y datos, y firma el token contra ese. El tenant efímero **viaja en el refresh token** (`demoTenantId`): sin eso, el primer refresh devolvería al visitante a la plantilla. La purga corre por el cron diario de Vercel (`GET /api/admin/demo/purge`, autenticado con `DEMO_PURGE_SECRET` o `CRON_SECRET`) y también en cada login de demo. **Sin la env var, el endpoint responde 404** (apagado, no abierto: borra bases enteras). El recuadro del login se enciende con `VITE_DEMO_LOGIN=true` y está apagado por default, para que un cliente real no vea credenciales de prueba.
- **Refresh de token compartido** ([frontend/src/api/client.js](frontend/src/api/client.js)): N requests con 401 simultáneos disparan UN solo `POST /refresh`. El código `TENANT_INACTIVE` fuerza logout sin intentar refresh.

## 7. Trampas conocidas

- `build:electron` usa `base: './'` (Electron carga por `file://`) y el build web usa `base: '/'`. Un build cruzado deja rutas rotas y silenciosas.
- `build:electron` tiene hardcodeada la URL de producción del backend en el script de `package.json`.
- **Electron no arranca desde la terminal de Claude Code sin desactivar una variable.** El harness setea `ELECTRON_RUN_AS_NODE=1`, y con eso `electron` corre como un Node pelado: `require('electron')` devuelve la ruta al binario y `app` queda `undefined`. Antes de cualquier `electron ...` hay que hacer `unset ELECTRON_RUN_AS_NODE`.
- El smoke del proceso principal es `npm run smoke` desde la raíz ([scripts/smoke-electron.cjs](scripts/smoke-electron.cjs)). Necesita `desktop/build/` ya generado y verifica main, preload y los 11 canales de IPC. Corre en el CI del raíz con `xvfb-run`.
- Los tests del backend necesitan `--experimental-vm-modules` (proyecto ESM puro). Correr `jest` pelado falla.
- Timezone: las fechas manuales del formulario se serializan a UTC y se corren un día en GMT-3 (Bug 2). Cualquier campo `date` nuevo arrastra el mismo problema.

## 8. Flujo de trabajo

Loop por hito: **testear (RED) → codear (GREEN) → emprolijar → commitear → pushear (submódulo primero) → verificar → siguiente hito.**

Completar la feature ENTERA incluidos los flecos, y testear el flujo completo antes de reportar. No frenar a preguntar salvo decisión destructiva o de alcance.

## 9. Modelos por tipo de trabajo

| Trabajo | Modelo |
|---------|--------|
| Diseño de arquitectura, multi-tenant, decisiones de contrato de datos | `opus` |
| Verificación contra spec, code review, auditoría | `opus` |
| Implementación de tasks ya definidas, tests, refactors mecánicos | `sonnet` |
| Exploración del repo, búsqueda, lectura | `sonnet` |
| Cambios de una línea, renames, bumps de versión | `haiku` |

Todo lo que toque `backend/src/db/` o la resolución de tenant va con `opus`: un error ahí filtra datos entre clientes.
