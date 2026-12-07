# Filtro de 2 llamadas (Android 10+)

- 1.ª llamada de un número que NO está en tus contactos → se cuelga sola (queda en el registro de llamadas, sin notificación).
- Si ese mismo número vuelve a llamar dentro de la ventana elegida (3–30 min, por defecto 10) → entra normal.
- Tus contactos nunca pasan por el filtro (Android no se los muestra a la app).

## Cómo obtener el APK sin instalar nada (GitHub)
1. Crea un repositorio nuevo en github.com (puede ser privado).
2. "Add file → Upload files" y sube TODO el contenido de esta carpeta (incluida `.github`).
3. Pestaña **Actions** → espera a que "Compilar APK" termine en verde (~3–5 min).
4. Entra a esa ejecución → sección **Artifacts** → descarga `FiltroLlamadas-apk` (zip con `app-debug.apk`).

## Instalar en el Samsung S23 Ultra
1. Pasa `app-debug.apk` al celular y ábrelo. Permite "instalar apps desconocidas" para esa app cuando lo pida.
2. Abre "Filtro 2 llamadas" → **Dar permiso** → elígela como app de identificación de llamadas y spam.
3. Elige la ventana de minutos. Listo.

Para desactivar: apaga el interruptor en la app o desinstálala.
