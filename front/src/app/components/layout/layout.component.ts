import { CatalogService } from '../../services/catalog.service';
import { Component, computed, inject } from '@angular/core';
import { Auth } from '../../core/auth';
import { Router, RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatDialog } from '@angular/material/dialog';
import { ChangePasswordDialogComponent } from '../shared/change-password-dialog/change-password-dialog.component';
import { ThemeService } from '../../services/theme.service';
import { LogoComponent } from '../shared/logo/logo.component';

@Component({
  selector: 'app-layout',
  imports: [
    RouterOutlet, RouterLink, RouterLinkActive,
    MatToolbarModule,
    MatIconModule, MatButtonModule, MatMenuModule, MatTooltipModule,
    LogoComponent
  ],
  templateUrl: './layout.component.html',
  styleUrl: './layout.component.scss'
})
export class LayoutComponent {
  theme = inject(ThemeService);
  readonly auth = inject(Auth);
  private readonly dialog = inject(MatDialog);
  readonly catalogs = inject(CatalogService);
  private router = inject(Router);

  get initial(): string {
    return (this.auth.account()?.displayName ?? this.auth.account()?.username ?? '?').charAt(0).toUpperCase();
  }

  logout() {
    this.auth.logout().subscribe({ next: () => void this.router.navigateByUrl('/acceso') });
  }

  navItems = [
    { label: 'Dashboard',     icon: 'dashboard',     route: '/dashboard' },
    { label: 'Proyectos',     icon: 'folder',        route: '/projects' },
    { label: 'Tareas',        icon: 'task_alt',      route: '/tasks' },
    { label: 'Capacidad', icon: 'date_range', route: '/capacity' },
    { label: 'Incidentes', icon: 'report_problem', route: '/incidentes' },
    { label: 'Horas extras', icon: 'more_time', route: '/overtime' },
    { label: 'Equipo',        icon: 'group',         route: '/team' },
    { label: 'Recordatorios', icon: 'notifications', route: '/reminders' }
  ];

  /** Entradas del menú según los permisos del perfil: cada módulo pide poder verlo. */
  private readonly viewPermission: Record<string, string> = {
    '/projects': 'PROJECTS_VIEW', '/tasks': 'TASKS_VIEW', '/capacity': 'CAPACITY_VIEW', '/incidentes': 'INCIDENTS_VIEW',
    '/overtime': 'OVERTIME_VIEW', '/team': 'TEAM_VIEW', '/reminders': 'REMINDERS_VIEW',
  };

  readonly items = computed(() => [
    ...this.navItems.filter(i => !this.viewPermission[i.route] || this.auth.can(this.viewPermission[i.route])),
    ...(this.auth.can('USERS_VIEW') ? [{ label: 'Usuarios', icon: 'manage_accounts', route: '/usuarios' }] : []),
    ...(this.auth.can('PROFILES_VIEW') ? [{ label: 'Perfiles', icon: 'admin_panel_settings', route: '/perfiles' }] : []),
  ]);

  changePassword() {
    this.dialog.open(ChangePasswordDialogComponent, { width: '420px', maxWidth: '95vw' });
  }

  constructor() {
    void this.catalogs.load();
    void this.theme.load();
  }

  isTasksRoute(): boolean {
    return this.router.url.includes('/tasks');
  }
  isOvertimeRoute(): boolean {
    return this.router.url.split('?')[0] === '/overtime';
  }
}
