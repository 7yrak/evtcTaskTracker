import { DOCUMENT } from '@angular/common';
import { HttpBackend, HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { catchError, map, of, switchMap, tap, throwError } from 'rxjs';
import { API_BASE_URL } from '../config/api.config';

/** Códigos del catálogo de permisos del servidor (`Permission` en el backend), p. ej. `TASKS_EDIT`. */
export type PermissionCode = string;
export interface ProfileRef { id: number; code: string; name: string; }
export interface AuthSession {
  username: string; displayName: string; profile: ProfileRef; permissions: PermissionCode[];
  /** Código del perfil, solo por compatibilidad: la interfaz decide por permisos, nunca por este valor. */
  role: string;
}
interface CsrfToken { headerName: string; token: string; }

/** Ruta interna segura para volver tras el login (evita redirecciones abiertas). */
export function safeReturnUrl(value: string | null | undefined): string {
  if (!value || !value.startsWith('/') || value.startsWith('//') || value.includes('\\') || value.length > 512) return '/dashboard';
  return value.startsWith('/acceso') ? '/dashboard' : value;
}

@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly document = inject(DOCUMENT);
  private readonly http = inject(HttpClient);
  private readonly base = new URL('./', this.document.baseURI);
  readonly account = signal<AuthSession | null>(null);
  private readonly granted = computed(() => new Set(this.account()?.permissions ?? []));

  /**
   * ¿Tiene el perfil de la sesión este permiso? Solo ordena la interfaz (ocultar o deshabilitar): quien decide
   * es siempre el servidor, que revisa el permiso en cada llamada.
   */
  can(permission: PermissionCode): boolean { return this.granted().has(permission); }
  /** Basta con uno de los permisos. */
  canAny(...permissions: PermissionCode[]): boolean { return permissions.some(p => this.granted().has(p)); }

  endpoint(path: string) { return new URL(path, this.base).toString(); }

  csrf() { return this.http.get<CsrfToken>(this.endpoint('auth/csrf')); }

  session() {
    return this.http.get<AuthSession>(this.endpoint('auth/session')).pipe(tap(value => this.account.set(value)));
  }

  login(username: string, password: string) {
    const body = new URLSearchParams({ username, password }).toString();
    return this.csrf().pipe(
      switchMap(csrf => this.http.post(this.endpoint('auth/login'), body, {
        headers: { [csrf.headerName]: csrf.token, 'Content-Type': 'application/x-www-form-urlencoded' },
      })),
      switchMap(() => this.session()),
    );
  }

  changePassword(currentPassword: string, newPassword: string) {
    return this.csrf().pipe(switchMap(csrf => this.http.post<void>(this.endpoint('auth/password'),
      { currentPassword, newPassword }, { headers: { [csrf.headerName]: csrf.token } })));
  }

  logout() {
    return this.csrf().pipe(
      switchMap(csrf => this.http.post(this.endpoint('auth/logout'), null, { headers: { [csrf.headerName]: csrf.token } })),
      map(() => { this.account.set(null); }),
    );
  }
}

/**
 * Solo un 401 cierra la sesión. Un 403 marcado como rechazo por rol (`X-TaskTracker-Denied: role`) impide esa
 * acción pero la persona sigue dentro y ve el mensaje del servidor.
 */
export function endsSession(status: number, _denied?: string | null): boolean {
  return status === 401;
}

/** Ruta protegida por permiso (`data: { permission: 'USERS_VIEW' }`): quien no lo tiene vuelve al inicio. */
export const permissionGuard: CanActivateFn = (route) => {
  const auth = inject(Auth);
  const router = inject(Router);
  const needed = route.data['permission'] as PermissionCode | undefined;
  return !needed || auth.can(needed) ? true : router.createUrlTree(['/dashboard']);
};

export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(Auth);
  const router = inject(Router);
  return auth.session().pipe(
    map(() => true),
    catchError(() => of(router.createUrlTree(['/acceso'], { queryParams: state.url === '/' ? {} : { volver: state.url } }))),
  );
};

/** Añade el token CSRF a las escrituras y devuelve al login cuando la sesión expira. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(Auth);
  const router = inject(Router);
  const snack = inject(MatSnackBar);
  const raw = new HttpClient(inject(HttpBackend));
  const api = API_BASE_URL.replace(/\/$/, '');
  if (!(request.url === api || request.url.startsWith(api + '/'))) return next(request);
  const send = ['GET', 'HEAD', 'OPTIONS'].includes(request.method)
    ? next(request)
    : raw.get<CsrfToken>(auth.endpoint('auth/csrf')).pipe(
        switchMap(csrf => next(request.clone({ setHeaders: { [csrf.headerName]: csrf.token } }))),
      );
  return send.pipe(catchError((error: HttpErrorResponse) => {
    if (endsSession(error.status, error.headers?.get('X-TaskTracker-Denied'))) {
      auth.account.set(null);
      void router.navigate(['/acceso'], { queryParams: { estado: 'expirada', volver: safeReturnUrl(router.url) } });
    }
    if (error.status === 403 && error.headers?.get('X-TaskTracker-Denied') === 'role') {
      snack.open(error.error?.message ?? 'Tu rol no permite esta acción.', 'Cerrar', { duration: 6000 });
    }
    return throwError(() => error);
  }));
};
