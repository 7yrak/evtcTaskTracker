import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Auth } from '../../../core/auth';

/** Cambio de la propia contraseña (cualquier rol). La mínima exigida por el servidor es de 10 caracteres. */
@Component({
  selector: 'app-change-password-dialog',
  imports: [FormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Cambiar contraseña</h2>
    <form (ngSubmit)="submit()" novalidate>
      <mat-dialog-content class="fields">
        @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
        <mat-form-field appearance="outline">
          <mat-label>Contraseña actual</mat-label>
          <input matInput type="password" name="current" autocomplete="current-password" [(ngModel)]="current" required>
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Contraseña nueva</mat-label>
          <input matInput type="password" name="next" autocomplete="new-password" [(ngModel)]="next" required>
          <mat-hint>Mínimo 10 caracteres</mat-hint>
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Repite la contraseña nueva</mat-label>
          <input matInput type="password" name="again" autocomplete="new-password" [(ngModel)]="again" required>
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="busy()">Guardar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`.fields { display: flex; flex-direction: column; gap: 6px; min-width: 280px; } .error { color: var(--mat-sys-error, #b3261e); margin: 0 0 8px; }`],
})
export class ChangePasswordDialogComponent {
  private readonly auth = inject(Auth);
  private readonly ref = inject(MatDialogRef<ChangePasswordDialogComponent>);
  private readonly snack = inject(MatSnackBar);

  current = '';
  next = '';
  again = '';
  readonly busy = signal(false);
  readonly error = signal('');

  submit() {
    if (this.busy()) return;
    if (this.next.length < 10) { this.error.set('La contraseña nueva debe tener al menos 10 caracteres.'); return; }
    if (this.next !== this.again) { this.error.set('Las contraseñas nuevas no coinciden.'); return; }
    this.busy.set(true);
    this.error.set('');
    this.auth.changePassword(this.current, this.next).subscribe({
      next: () => { this.snack.open('Contraseña actualizada.', 'Cerrar', { duration: 4000 }); this.ref.close(true); },
      error: (e: HttpErrorResponse) => {
        this.busy.set(false);
        this.error.set(e.error?.message ?? 'No se pudo cambiar la contraseña.');
      },
    });
  }
}
