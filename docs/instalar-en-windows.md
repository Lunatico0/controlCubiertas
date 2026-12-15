# Cómo instalar TireOps en Windows

Guía corta para la PC de la oficina.

## Por qué aparece un aviso azul

TireOps todavía no tiene una firma digital de Microsoft (cuesta una suscripción anual). Por eso, la primera vez que abrís el instalador, Windows muestra una pantalla azul que dice **"Windows protegió su PC"**. No es un virus: es el aviso que Windows pone a cualquier programa que no conoce.

## Pasos

1. Descargá el instalador desde la página de releases: <https://github.com/Lunatico0/controlCubiertas/releases/latest>. El archivo se llama `TireOps-Setup-X.Y.Z.exe`.
2. Si el navegador dice que el archivo "no se descarga con frecuencia", tocá los tres puntos al lado de la descarga y elegí **Conservar** (en Edge puede pedirte **Conservar de todos modos**).
3. Abrí el instalador con doble clic.
4. En la pantalla azul "Windows protegió su PC", hacé clic en **Más información** (el texto chico, abajo del mensaje).
5. Aparece el botón **Ejecutar de todos modos**. Hacé clic ahí.
6. Seguí el instalador como cualquier otro programa. Al terminar queda el ícono de TireOps en el escritorio.

Esto se hace **una sola vez**. Las actualizaciones siguientes se bajan solas desde la app y no vuelven a mostrar el aviso en la mayoría de los casos.

## Cómo saber que el archivo es el original (opcional)

En cada release hay un archivo `SHA256SUMS.txt`. Para comparar:

1. Abrí PowerShell en la carpeta de Descargas.
2. Corré: `Get-FileHash .\TireOps-Setup-X.Y.Z.exe -Algorithm SHA256`
3. El código que aparece tiene que ser igual al que dice `SHA256SUMS.txt` para ese archivo.

Si no coincide, no lo instales y avisá.

## Si el antivirus lo bloquea

Algunos antivirus (no el de Windows) pueden mandar el instalador a cuarentena. En ese caso, restauralo desde el antivirus y marcá "permitir". Si no sabés cómo, avisá antes de desactivar nada.
