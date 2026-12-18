import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { Member, MemberUsage } from '../../../models/member.model';

export interface MemberOffboardData {
  member: Member;
  usage: MemberUsage;
  /** Se llegó aquí al intentar eliminar a alguien con historial. */
  fromDelete: boolean;
}

@Component({
  selector: 'app-member-offboard-dialog',
  imports: [FormsModule, MatDialogModule, MatButtonModule, MatCheckboxModule],
  template: `
    <h2 mat-dialog-title>Dar de baja a {{ data.member.name }}</h2>
    <mat-dialog-content>
      @if (data.fromDelete) {
        <p class="note">No se puede eliminar porque tiene historial. Puedes darle de baja y ese historial se conserva.</p>
      }
      <p>Ya no aparecerá para asignarle trabajo. Se conservan sus horas, ausencias y proyectos, y puedes reactivar a esta persona cuando quieras.</p>

      @if (data.usage.futureAssignments) {
        <mat-checkbox [(ngModel)]="endAssignments">Terminar desde hoy sus asignaciones en Capacidad</mat-checkbox>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Cancelar</button>
      <button mat-flat-button color="primary" [mat-dialog-close]="{ endAssignments }">Dar de baja</button>
    </mat-dialog-actions>
  `,
  styles: [`
    .note { background: var(--blue-soft); border-left: 4px solid var(--blue); border-radius: var(--radius-sm); padding: 8px 12px; }
  `]
})
export class MemberOffboardDialogComponent {
  readonly data = inject<MemberOffboardData>(MAT_DIALOG_DATA);
  endAssignments = true;
}
