// La API vive en el mismo origen que sirve el frontend, bajo `<base href>/api`.
const base = new URL(document.querySelector('base')?.href || '/', window.location.origin);
export const API_BASE_URL = new URL('api', base).toString();
