import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Auth } from '../../core/auth';
import { Profile } from '../../models/profile.model';
import { AppUser } from '../../models/user.model';
import { ProfileService } from '../../services/profile.service';
import { UserService } from '../../services/user.service';
import { ConfirmDialogComponent } from '../shared/confirm-dialog/confirm-dialog.component';

/**
 * Administración de usuarios con login local. Cada usuario tiene un perfil; solo se pueden asignar (y gestionar) perfiles
 * de menor alcance que el propio, y el servidor lo verifica: aquí solo se ofrecen los que corresponden.
 */
@Component({
  selector: 'app-users',
  imports: [DatePipe, FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatIconModule, MatInputModule,
    MatSelectModule, MatSlideToggleModule],
  template: `
    <section class="page">
      <header class="head">
        <div>
          <h1>Usuarios</h1>
          <p class="hint">Personas que pueden iniciar sesión. Son independientes de «Equipo», que es quien aparece en Capacidad.</p>
        </div>
        @if (canCreate()) { <button mat-flat-button type="button" (click)="startCreate()"><mat-icon>person_add</mat-icon>Nuevo usuario</button> }
      </header>

      @if (form(); as f) {
        <form class="card" (ngSubmit)="save()" novalidate>
          <h2>{{ f.id ? 'Editar ' + f.username : 'Nuevo usuario' }}</h2>
          @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
          <div class="grid">
            @if (!f.id) {
              <mat-form-field appearance="outline"><mat-label>Usuario</mat-label>
                <input matInput name="username" [(ngModel)]="f.username" autocomplete="off" required>
                <mat-hint>3 a 40: letras, números, punto o guion</mat-hint></mat-form-field>
            }
            <mat-form-field appearance="outline"><mat-label>Nombre</mat-label>
              <input matInput name="displayName" [(ngModel)]="f.displayName" required></mat-form-field>
            <mat-form-field appearance="outline"><mat-label>Perfil</mat-label>
              <mat-select name="profileId" [(ngModel)]="f.profileId" [disabled]="f.username === me()" required>
                @for (p of assignable(f.profileId); track p.id) { <mat-option [value]="p.id">{{ p.name }}</mat-option> }
              </mat-select>
              <mat-hint>{{ describe(f.profileId) }}</mat-hint></mat-form-field>
            @if (!f.id) {
              <mat-form-field appearance="outline"><mat-label>Contraseña inicial</mat-label>
                <input matInput type="password" name="password" [(ngModel)]="f.password" autocomplete="new-password" required>
                <mat-hint>Mínimo 10 caracteres</mat-hint></mat-form-field>
            } @else {
              <mat-slide-toggle name="enabled" [(ngModel)]="f.enabled" [disabled]="f.username === me()">Puede iniciar sesión</mat-slide-toggle>
            }
          </div>
          <div class="actions">
            <button mat-button type="button" (click)="form.set(null)">Cancelar</button>
            <button mat-flat-button type="submit" [disabled]="busy()">Guardar</button>
          </div>
        </form>
      }

      @if (resetting(); as r) {
        <form class="card" (ngSubmit)="doReset()" novalidate>
          <h2>Nueva contraseña para {{ r.username }}</h2>
          @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
          <mat-form-field appearance="outline"><mat-label>Contraseña nueva</mat-label>
            <input matInput type="password" name="np" [(ngModel)]="newPassword" autocomplete="new-password" required>
            <mat-hint>Mínimo 10 caracteres</mat-hint></mat-form-field>
          <div class="actions">
            <button mat-button type="button" (click)="resetting.set(null)">Cancelar</button>
            <button mat-flat-button type="submit" [disabled]="busy()">Cambiar</button>
          </div>
        </form>
      }

      <table class="users" aria-label="Usuarios">
        <thead><tr><th>Usuario</th><th>Nombre</th><th>Perfil</th><th>Estado</th><th>Último acceso</th><th><span class="sr-only">Acciones</span></th></tr></thead>
        <tbody>
          @for (u of users(); track u.id) {
            <tr [class.off]="!u.enabled">
              <td>{{ u.username }}</td>
              <td>{{ u.displayName }}</td>
              <td>{{ u.profile.name }}</td>
              <td>{{ u.enabled ? 'Activo' : 'Desactivado' }}</td>
              <td>{{ u.lastLoginAt ? (u.lastLoginAt | date:'dd/MM/yyyy HH:mm') : 'Nunca' }}</td>
              <td class="row-actions">
                @if (u.manageable) {
                  @if (canEdit()) {
                  <button mat-icon-button type="button" (click)="startEdit(u)" [attr.aria-label]="'Editar ' + u.username"><mat-icon>edit</mat-icon></button>
                  <button mat-icon-button type="button" (click)="startReset(u)" [attr.aria-label]="'Cambiar contraseña de ' + u.username"><mat-icon>key</mat-icon></button>
                  }
                  @if (canDelete() && u.username !== me()) {
                    <button mat-icon-button type="button" (click)="remove(u)" [attr.aria-label]="'Borrar ' + u.username"><mat-icon>delete</mat-icon></button>
                  }
                }
              </td>
            </tr>
          } @empty { <tr><td colspan="6">Sin usuarios.</td></tr> }
        </tbody>
      </table>
    </section>
  `,
  styles: [`
    .page { padding: 24px; max-width: 980px; margin: 0 auto; display: flex; flex-direction: column; gap: 16px; }
    .head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; flex-wrap: wrap; }
    h1 { margin: 0; } .hint { margin: 4px 0 0; color: var(--text-muted); }
    .card { border: 1px solid var(--border, #ccc); border-radius: 12px; padding: 16px; display: flex; flex-direction: column; gap: 8px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 8px 16px; align-items: center; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; }
    .error { color: var(--mat-sys-error, #b3261e); margin: 0; }
    table.users { width: 100%; border-collapse: collapse; }
    th, td { text-align: left; padding: 8px 10px; border-bottom: 1px solid var(--border, #ddd); }
    .sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
    tr.off td { opacity: .6; } .row-actions { white-space: nowrap; text-align: right; }
    @media (max-width: 720px) { th:nth-child(5), td:nth-child(5) { display: none; } }
  `],
})
export class UsersComponent {
  private readonly api = inject(UserService);
  private readonly profilesApi = inject(ProfileService);
  private readonly auth = inject(Auth);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);

  readonly users = signal<AppUser[]>([]);
  readonly profiles = signal<Profile[]>([]);
  readonly form = signal<{ id: number | null; username: string; displayName: string; profileId: number | null; password: string; enabled: boolean } | null>(null);
  readonly resetting = signal<AppUser | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  newPassword = '';

  me = () => this.auth.account()?.username;
  canCreate = () => this.auth.can('USERS_CREATE');
  canEdit = () => this.auth.can('USERS_EDIT');
  canDelete = () => this.auth.can('USERS_DELETE');

  /** Perfiles que se pueden asignar; al editar se conserva el actual aunque no se pueda reasignar (queda visible). */
  assignable(current: number | null): Profile[] {
    return this.profiles().filter(p => p.assignable || p.id === current);
  }

  describe(id: number | null): string {
    const p = this.profiles().find(x => x.id === id);
    return p ? `${p.permissions.length} permisos${p.description ? ' · ' + p.description : ''}` : '';
  }

  constructor() { this.load(); this.profilesApi.getAll().subscribe(list => this.profiles.set(list)); }

  load() { this.api.getAll().subscribe(list => this.users.set(list)); }

  startCreate() {
    this.resetting.set(null); this.error.set('');
    const first = this.profiles().find(p => p.assignable && p.code === 'MEMBER') ?? this.profiles().find(p => p.assignable);
    this.form.set({ id: null, username: '', displayName: '', profileId: first?.id ?? null, password: '', enabled: true });
  }

  startEdit(u: AppUser) {
    this.resetting.set(null); this.error.set('');
    this.form.set({ id: u.id, username: u.username, displayName: u.displayName, profileId: u.profile.id, password: '', enabled: u.enabled });
  }

  startReset(u: AppUser) {
    this.form.set(null); this.error.set(''); this.newPassword = '';
    this.resetting.set(u);
  }

  save() {
    const f = this.form();
    if (!f || this.busy()) return;
    if (f.profileId == null) { this.error.set('Elige un perfil.'); return; }
    this.busy.set(true); this.error.set('');
    const call = f.id
      ? this.api.update(f.id, { displayName: f.displayName, profileId: f.profileId, enabled: f.enabled })
      : this.api.create({ username: f.username, displayName: f.displayName, profileId: f.profileId, password: f.password });
    call.subscribe({
      next: () => { this.busy.set(false); this.form.set(null); this.load(); },
      error: (e: HttpErrorResponse) => this.fail(e),
    });
  }

  doReset() {
    const target = this.resetting();
    if (!target || this.busy()) return;
    this.busy.set(true); this.error.set('');
    this.api.resetPassword(target.id, this.newPassword).subscribe({
      next: () => { this.busy.set(false); this.resetting.set(null); this.snack.open('Contraseña actualizada.', 'Cerrar', { duration: 4000 }); },
      error: (e: HttpErrorResponse) => this.fail(e),
    });
  }

  remove(u: AppUser) {
    this.dialog.open(ConfirmDialogComponent, { data: { message: `¿Borrar el usuario «${u.username}»? Ya no podrá iniciar sesión.` } })
      .afterClosed().subscribe(ok => {
        if (!ok) return;
        this.api.delete(u.id).subscribe({
          next: () => this.load(),
          error: (e: HttpErrorResponse) => this.snack.open(e.error?.message ?? 'No se pudo borrar.', 'Cerrar', { duration: 6000 }),
        });
      });
  }

  private fail(e: HttpErrorResponse) {
    this.busy.set(false);
    this.error.set(e.error?.message ?? 'No se pudo completar la acción.');
  }
}
