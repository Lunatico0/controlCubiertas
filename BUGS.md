# Bugs de TireOps

> **No hay bugs abiertos conocidos** (revisado el 2026-12-17). Lo de abajo es el historial de los que se encontraron y cómo se cerraron, para no volver a "descubrirlos". Los primeros salieron del E2E del 2026-06-17 (Chrome DevTools MCP).

---

## 🔴 Bug 1 — El historial desaparece de la UI tras asignar/desasignar

- **Estado:** `[x]` CERRADO (2026-08-28)
- **Severidad:** media (alarma al usuario: parece pérdida de datos)
- **Síntoma:** Después de **Asignar** (y probablemente **Desasignar**) una cubierta, el modal de detalle muestra `Historial: 0 registros / "No hay registros en el historial"`, `Fecha de alta: No registrada` y `Total asignaciones: 0`.
- **Realidad:** Los datos están intactos en el backend. `GET /api/tires/:id` devuelve las entradas correctas (Alta + Asignación). Al **recargar la página** y reabrir el detalle, el historial vuelve completo.
- **Causa probable:** Tras el `PATCH /api/tires/:id/assign` se actualiza el estado local del detalle con la respuesta del PATCH (que viene **sin el `history` populado**) en lugar de re-fetchear la fuente de verdad (`GET /api/tires/:id`).
- **Dónde mirar:**
  - [frontend/src/components/TireDetails/](frontend/src/components/TireDetails/)
  - [frontend/src/hooks/useTireAction.js](frontend/src/hooks/useTireAction.js)
  - [frontend/src/hooks/useTireDetails.js](frontend/src/hooks/useTireDetails.js)
- **Fix propuesto:** Tras una acción (assign/unassign/status/correct) re-fetchear `GET /api/tires/:id` y setear ese resultado como estado del detalle, en vez de confiar en lo que devuelve la mutación.
- **CÓMO SE CERRÓ (2026-08-28):** el re-fetch YA existía (`refresh` en [useTireAction.js](frontend/src/hooks/useTireAction.js), que llama a `fetchTireById`), y por eso el QA del flujo del operario **no pudo reproducir el bug**. Lo que fallaba era el ORDEN: el refresco corría *después* del bloque de impresión, secuencialmente. Con la impresión resolviendo bien no pasa nada; con la promesa de impresión colgada —el modo de falla documentado de `usePrintEngine`— el `await print(...)` no vuelve nunca y el refresco no llega a ejecutarse, así que el drawer se queda con la respuesta de la mutación, que viene **sin `history` populado**: "0 registros". El fix es de orden, no de datos: el refresco subió a inmediatamente después de la mutación, antes de imprimir. Es la misma doctrina que ya rige el resto del flujo (la impresión es un efecto posterior y no gatea nada). Cubierto por [refrescoNoDependeDeImprimir.test.jsx](frontend/src/tests/refrescoNoDependeDeImprimir.test.jsx), que falla si el refresco vuelve a depender de la impresión.

---

## 🟡 Bug 2 — La fecha de alta se guarda corrida un día

- **Estado:** `[x]` CERRADO (2026-12-15). El alta ya mandaba la fecha anclada al mediodía (`dateOnlyToLocalNoon` en AltaDrawer y el validator ancla a `T12:00:00.000Z`). Quedaba un caso latente en `correctData` (la fecha del formulario no se anclaba y además `addHistoryEntry` la pisaba con "ahora"): ahora se ancla y se respeta. Cubierto por `correccionesContrato.api.test.js`.
- **Severidad:** menor
- **Síntoma:** Cargué `17/6/2026` como fecha de alta y la cubierta quedó con `16/6/2026`.
- **Realidad:** La entrada de "Asignación" (que usa fecha del servidor) quedó correcta en `17/6`. El desfase es solo en el campo manual del form de alta.
- **Causa probable:** Desfase de timezone (UTC) al serializar el valor del input `date` del formulario de alta (se interpreta a medianoche UTC y resta horas según GMT-3).
- **Dónde mirar:**
  - [frontend/src/components/New/](frontend/src/components/New/)
  - [frontend/src/utils/date.js](frontend/src/utils/date.js)
- **Fix propuesto:** Normalizar la fecha a local (o enviar `YYYY-MM-DD` sin conversión a UTC) al construir el payload del alta.

---

## 🟠 Bug 3 — Referencias colgadas en `vehicle.tires[]` (integridad de datos)

- **Estado:** `[x]` mitigado en fase 04 — preventivo ya existía (`unassignVehicle` filtra el array); script de saneamiento de las refs preexistentes en [backend/scripts/sanitize-tire-refs.js](backend/scripts/sanitize-tire-refs.js) (correr sobre cada DB de tenant). _(antes:)_
- **Severidad:** media (datos inconsistentes en producción)
- **Síntoma:** En la DB real hay **12 referencias** en `vehicle.tires[]` que apuntan a cubiertas (`_id`) que **ya no existen** en la colección `tires`. Detectado al clonar la DB para la demo y correr `backend/scripts/verify-demo.js` (origen y demo dieron las mismas 12 → es preexistente, no lo introdujo el seed).
- **Causa probable:** Al borrar/descartar una cubierta no se la quita del array `tires[]` del vehículo que la tenía (falta limpieza de la relación inversa). Mismo patrón que el Bug 1: la app no mantiene la consistencia del grafo tras una acción.
- **Dónde mirar:**
  - [backend/src/controller/tire.controller.js](backend/src/controller/tire.controller.js)
  - [backend/src/controller/vehicle.controller.js](backend/src/controller/vehicle.controller.js)
  - [backend/src/services/tire.service.js](backend/src/services/tire.service.js)
- **Fix propuesto:** (1) Al desasignar/borrar una cubierta, hacer `$pull` del `_id` en `vehicle.tires`. (2) Script de saneamiento una sola vez para limpiar las 12 refs ya existentes. Ojo: el modelo no tiene back-ref automática en Mongoose, hay que mantener ambos lados a mano.

---

## 🔵 Observación de UX — N° de orden obligatorio en el front, opcional en el back

- **Estado:** `[x]` ALINEADO. El backend exige el N° de orden en todas las mutaciones (alta, estado, asignar, desasignar, corregir, corregir historial y deshacer). Cubierto por `contratoNumeroOrden.api.test.js` y `correccionesContrato.api.test.js`.
- **Detalle:** El frontend exige `N° de orden` en el alta y en la asignación (`"El número de orden es obligatorio"`), pero el backend lo acepta como opcional. Hay una desalineación de contrato front/back. Decidir cuál es la fuente de verdad y alinear.

---

---

## 🟠 Bug 5 — Crear vehículo asignando cubiertas explota

- **Estado:** `[x]` RESUELTO en fase 04 — `vehicle.controller` usa `addHistoryEntry` (colección History) en vez de `tire.history.push`. Cubierto por `vehicleWithTires.test.js`. _(antes:)_
- **Severidad:** media
- **Síntoma:** `POST /api/vehicles` con `tires: [ids]` falla. Solo funciona con `tires: []`.
- **Causa:** en [vehicle.controller.js](backend/src/controller/vehicle.controller.js) (~línea 53) hace `tire.history.push(...)`, pero el modelo `Tire` NO tiene campo `history` (el historial vive en la colección `History`) → `tire.history` es `undefined` y `.push` explota. Además `create` no tiene guard si `tires` viene `undefined`.
- **Detectado:** al aislar el test de integración (Hito 2a). El test pasa con `tires: []`; con cubiertas reales reventaría.
- **Fix propuesto:** reemplazar el `tire.history.push` por `addHistoryEntry` (que crea en la colección `History`) y setear `tire.vehicle`; agregar guard `(tires || [])`.

## 🔵 Limpieza — console.log de debug

- **Estado:** `[x]` hecho en hito 2b — quitados de `tire.service.js` (kmAlta/kmBaja/kmRecorridos) y `tire.controller.js` ("🧾 Receipt recibido").
- **Pendiente relacionado:** `[x]` `backend/src/services/tire.service.logged.js` ya no existe (verificado el 2026-12-15).

## 🟠 Bug 6: desasignar una cubierta sin "Alta" en el historial daba 500

- **Estado:** `[x]` RESUELTO el 2026-12-15 (backend `b43ccaa`). Cubierto por `src/tests/integration/desasignarSinAlta.test.js`.
- **Síntoma:** en la prueba en tablet, desasignar la #105 devolvió 500 "Tire validation failed: status required" y dejó una entrada de Desasignación huérfana.
- **Causa:** `recalculateTireState` (utils.js) arranca de cero y espera una entrada `Alta`. Una cubierta sembrada o importada sin esa entrada quedaba con `status` nulo. Además el recálculo ignoraba los km del alta (5000 km pasaban a 2000).
- **Fix:** el recálculo suma los km del `Alta`/`Corrección-Alta` y, si no hay alta, conserva el status y los km que ya tiene la cubierta.

## 🟠 Riesgo abierto: desasignar no es transaccional

- **Estado:** `[x]` RESUELTO (2026-12-15). Ahora se guardan cubierta y vehículo primero y recién después se reserva el número y se escribe el historial; si eso falla, se restaura lo guardado y se relanza. Un rechazo de validación no quema número. Cubierto por `desasignarTransaccional.api.test.js`.
- **Detalle:** `unassignVehicle` (services/tire.service.js) escribe la entrada de historial y reserva el número de comprobante ANTES de `tire.save()`. Si el save falla, queda una Desasignación huérfana y se quema un correlativo. Fix propuesto: hacerlo en una sesión/transacción de Mongo o guardar la cubierta primero y compensar si falla el historial.

## 🔵 Observación de UX: toast de error con prefijo "Error desconocido"

- **Estado:** `[x]` RESUELTO (2026-12-15). Cada acción tiene su contexto ("No se pudo asignar", "No se pudo desasignar"...) y los errores con campo se pintan en el formulario.
- **Detalle:** los errores de validación del backend se muestran como "Error desconocido: <mensaje>", con ícono de tacho. El mensaje es conocido; el prefijo confunde al operario. Revisar el mapeo de errores del cliente.

## 🛠️ Scripts de utilidad (backend/scripts/)

- [backend/scripts/inspect-db.js](backend/scripts/inspect-db.js) — inspecciona colecciones/volumen de la DB (solo lectura).
- [backend/scripts/seed-fake-db.js](backend/scripts/seed-fake-db.js) — clona la DB a `<DB>-Demo` anonimizando patentes/móviles/series. Idempotente. Solo escribe en la `-Demo`.
- [backend/scripts/verify-demo.js](backend/scripts/verify-demo.js) — valida integridad referencial y compara origen vs demo.

_Última actualización: 2026-12-17_
