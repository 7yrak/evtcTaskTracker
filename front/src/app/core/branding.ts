/**
 * Identidad corporativa de la aplicación. Es el único punto de configuración de marca.
 *
 * Para usar el logo oficial de Evertec, copie el archivo (SVG o PNG) a `front/public/` y
 * apunte `logoUrl` a él, por ejemplo `'evertec-logo.svg'`. Mientras `logoUrl` esté vacío
 * se muestra la marca genérica del producto. Este repositorio no incluye logos ni marcas
 * oficiales de Evertec.
 */
export const BRANDING = {
  company: 'Evertec',
  product: 'TaskTracker',
  /** Ruta relativa a `public/` del logo oficial; vacío = marca genérica del producto. */
  logoUrl: '',
} as const;
