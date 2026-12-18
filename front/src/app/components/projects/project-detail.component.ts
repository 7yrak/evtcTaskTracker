import { Component, inject, signal, computed, DestroyRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { map } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTabsModule } from '@angular/material/tabs';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ProjectService } from '../../services/project.service';
import { ProjectDetail } from '../../models/project.model';
import { PROJECT_STATUS_LABELS } from '../../shared/project-ui-utils';
import { ProjectDialogComponent } from '../shared/project-dialog/project-dialog.component';
import { Auth } from '../../core/auth';

@Component({
  selector:'app-project-detail',
  imports:[CommonModule, RouterLink, MatButtonModule, MatIconModule, MatTabsModule, MatProgressBarModule],
  templateUrl:'./project-detail.component.html', styleUrl:'./project-detail.component.scss',
})
export class ProjectDetailComponent {
  readonly auth = inject(Auth);
  private api = inject(ProjectService);
  private route = inject(ActivatedRoute);
  private destroy = inject(DestroyRef);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);
  data = signal<ProjectDetail | null>(null);
  loading = signal(true);
  error = signal('');
  tab = signal(0);
  readonly projectStatusLabels = PROJECT_STATUS_LABELS;
  private id = 0;
  private loadSequence = 0;

  constructor() {
    this.route.paramMap.pipe(map(params => Number(params.get('id'))), takeUntilDestroyed(this.destroy))
      .subscribe(id => { this.id = id; this.tab.set(0); this.data.set(null); this.load(); });
  }
  load() {
    const sequence = ++this.loadSequence;
    this.loading.set(true); this.error.set('');
    if (!Number.isSafeInteger(this.id) || this.id < 1) { this.error.set('El proyecto solicitado no es válido.'); this.loading.set(false); return; }
    this.api.detail(this.id)
      .pipe(takeUntilDestroyed(this.destroy)).subscribe({
        next: detail => { if (sequence !== this.loadSequence) return; this.data.set(detail); this.loading.set(false); },
        error: error => { if (sequence !== this.loadSequence) return; this.error.set(error.status === 404 ? 'El proyecto ya no existe.' : 'No se pudo cargar la ficha del proyecto.'); this.loading.set(false); },
      });
  }
  hours = computed(() => Math.round((this.data()?.overtime ?? []).reduce((sum,e) => sum + e.hours,0)*100)/100);
  editProject() {
    this.dialog.open(ProjectDialogComponent,{width:'560px',maxWidth:'96vw',data:this.data()!.project})
      .afterClosed().pipe(takeUntilDestroyed(this.destroy)).subscribe(result => {
        if (result) this.api.update(this.id,result).subscribe({next:() => this.load(),error:e => this.snack.open(e.error?.message || 'No se pudo guardar el proyecto','OK',{duration:4000})});
      });
  }
}
