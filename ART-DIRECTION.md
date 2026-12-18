# Dirección de arte: TireOps

Identidad visual de la app operativa y del panel de administración. **La fuente de verdad son las
variables CSS de `frontend/src/index.css` y `@utils/tokens`**; este documento explica el criterio. Varios
tests (`designTokens`, `elevacion`, `toastYDestructivo`) hacen cumplir la lista negra.

## 1. Principios

- **Del rubro, no genérico**: logística y flota. Serio, operativo, con identidad propia.
- **Claridad operativa**: herramienta de trabajo diario; legibilidad y densidad antes que decoración.
- **Carácter sin ruido**: la personalidad está en el color, la tipografía y los íconos, no en efectos.

## 2. Lista negra (no negociable)

- Gradientes decorativos de fondo y paleta índigo + slate genérica.
- Glassmorphism, blur y transparencias "vidrio".
- Bordes muy redondeados en todo (pill y 2xl por defecto).
- Borde de color en una sola arista de las cards.
- Sombras difusas grandes y uniformes flotando.
- Emojis como íconos.
- Layout "hero centrado con mucho aire vacío".

## 3. Color

- **Tema oscuro por defecto** y tema claro, ambos con variables (`--bg`, `--card`, `--bd`, `--tx`...).
- **Marca: lima `#C4ED2B`** (`--brand`) con texto `--brand-ink`. En tema claro el lima de texto baja a `#477307` para
  mantener el contraste.
- Colores de estado y de énfasis: familias `--ink-*` (texto) y `--st-*` (barras y badges): lime, teal, blue, purple,
  orange, red, magenta, amber. Cada estado de cubierta usa SIEMPRE el mismo color.
- Rojo reservado para peligro (desactivar, descartar, borrar).

## 4. Tipografía

- **IBM Plex Sans** para títulos y cuerpo (una sola familia).
- **IBM Plex Mono** para cifras y datos (KPIs, tablas, km, códigos): clase `.num`.
- La jerarquía se marca con peso y tamaño, no con color.

## 5. Iconografía

Un solo set lineal con el mismo trazo en toda la UI. Nada de emojis.

## 6. Superficies

- **Radios**: `--r-sm` 6px (inputs y botones), `--r-md` 10px, `--r-lg` 14px (cards y contenedores). Pill solo en
  badges chicos.
- **Bordes**: 1px sólido (`--bd`). Los bloques se separan con borde, no con sombra.
- **Sombras**: solo en overlays reales (modales, drawers, dropdowns) y sutiles.
- **Destacar una card**: fondo tinte del color funcional con borde del mismo tono. Nunca el borde de una sola arista.
- Color plano, sin gradientes.

## 7. Densidad y layout

Panel operativo de densidad media-alta: compacto y claro mejor que aireado y vacío. Menú lateral (rail en
tablet), contenido en grilla alineada, KPIs como fila de tarjetas con borde, tablas densas pero respirables.
Responsive: PC, tablet (la del taller, también en vertical) y celular.

> El producto se llama **TireOps** desde la versión 2.0.0. El repositorio conserva el nombre
> `controlCubiertas` por historia.
