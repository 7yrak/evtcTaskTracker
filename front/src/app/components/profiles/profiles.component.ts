import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Auth } from '../../core/auth';
import { ACTION_COLUMNS, PermissionCatalog, Profile, togglePermission } from '../../models/profile.model';
import { ProfileService } from '../../services/profile.service';
import { ConfirmDialogComponent } from '../shared/confirm-dialog/confirm-dialog.component';

interface Draft { id: number | null; name: string; description: string; system: boolean; permissions: Set<string>; editable: boolean; }

/**
 * Perfiles y matriz de permisos. Cualquiera con «Ver perfiles» consulta qué puede hacer cada perfil; crear, editar y
 * eliminar exigen su propio permiso, y el servidor impide otorgar permisos que quien edita no tiene o tocar perfiles de
 * igual o mayor alcance (aquí solo se deshabilita lo que no corresponde).
 */
@Component({
  selector: 'app-profiles',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatIconModule],
  templateUrl: './profiles.component.html',
  styleUrl: './profiles.component.scss',
})
export class ProfilesComponent {
  private readonly api = inject(ProfileService);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  readonly auth = inject(Auth);

  readonly columns = ACTION_COLUMNS;
  readonly profiles = signal<Profile[]>([]);
  readonly catalog = signal<PermissionCatalog>({ modules: [] });
  readonly draft = signal<Draft | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly canCreate = computed(() => this.auth.can('PROFILES_CREATE'));

  constructor() {
    this.api.catalog().subscribe(c => this.catalog.set(c));
    this.load();
  }

  load(selectId?: number) {
    this.api.getAll().subscribe(list => {
      this.profiles.set(list);
      const keep = selectId ?? this.draft()?.id ?? list[0]?.id ?? null;
      const found = list.find(p => p.id === keep);
      if (found) this.open(found); else this.draft.set(null);
    });
  }

  open(p: Profile) {
    this.error.set('');
    this.draft.set({ id: p.id, name: p.name, description: p.description ?? '', system: p.system,
      permissions: new Set(p.permissions), editable: p.editable });
  }

  startCreate() {
    this.error.set('');
    this.draft.set({ id: null, name: '', description: '', system: false, permissions: new Set(), editable: true });
  }

  current(): Profile | undefined { const d = this.draft(); return d?.id ? this.profiles().find(p => p.id === d.id) : undefined; }

  has(permission: string): boolean { return this.draft()?.permissions.has(permission) ?? false; }

  /** Una casilla se puede cambiar si el perfil es editable y quien edita tiene ese permiso (no se otorga lo que no se tiene). */
  disabled(permission: string): boolean {
    const d = this.draft();
    return !d || !d.editable || this.busy() || !this.auth.can(permission);
  }

  actionOf(module: { actions: { action: string; permission: string }[] }, action: string): string | null {
    return module.actions.find(a => a.action === action)?.permission ?? null;
  }

  toggle(module: PermissionCatalog['modules'][number], permission: string, on: boolean) {
    const d = this.draft();
    if (!d) return;
    this.draft.set({ ...d, permissions: togglePermission(d.permissions, module, permission, on) });
  }

  /** Marcar o quitar toda una fila de módulo (solo lo que el perfil de quien edita puede otorgar). */
  toggleModule(module: PermissionCatalog['modules'][number], on: boolean) {
    const d = this.draft();
    if (!d) return;
    const next = new Set(d.permissions);
    module.actions.filter(a => this.auth.can(a.permission)).forEach(a => on ? next.add(a.permission) : next.delete(a.permission));
    this.draft.set({ ...d, permissions: next });
  }

  count(): number { return this.draft()?.permissions.size ?? 0; }

  save() {
    const d = this.draft();
    if (!d || this.busy()) return;
    this.busy.set(true); this.error.set('');
    const body = { name: d.name, description: d.description, permissions: [...d.permissions] };
    (d.id ? this.api.update(d.id, body) : this.api.create(body)).subscribe({
      next: saved => { this.busy.set(false); this.snack.open('Perfil guardado.', 'Cerrar', { duration: 4000 }); this.load(saved.id); },
      error: (e: HttpErrorResponse) => { this.busy.set(false); this.error.set(e.error?.message ?? 'No se pudo guardar el perfil.'); },
    });
  }

  remove() {
    const p = this.current();
    if (!p) return;
    this.dialog.open(ConfirmDialogComponent, { data: { message: `¿Eliminar el perfil «${p.name}»? No se puede deshacer.` } })
      .afterClosed().subscribe(ok => {
        if (!ok) return;
        this.api.delete(p.id).subscribe({
          next: () => { this.draft.set(null); this.load(); },
          error: (e: HttpErrorResponse) => this.snack.open(e.error?.message ?? 'No se pudo eliminar.', 'Cerrar', { duration: 6000 }),
        });
      });
  }
}
