import { Routes } from '@angular/router';
import { authGuard, permissionGuard } from './core/auth';
import { LayoutComponent } from './components/layout/layout.component';

export const routes: Routes = [
  { path: 'acceso', loadComponent: () => import('./components/login/login.component').then(m => m.LoginComponent) },
  {
    path: '',
    component: LayoutComponent,
    canActivate: [authGuard],
    canActivateChild: [authGuard],
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      {
        path: 'dashboard',
        loadComponent: () => import('./components/dashboard/dashboard.component').then(m => m.DashboardComponent)
      },
      {
        path: 'projects',
        loadComponent: () => import('./components/projects/projects.component').then(m => m.ProjectsComponent)
      },
      { path: 'projects/:id', loadComponent: () => import('./components/projects/project-detail.component').then(m => m.ProjectDetailComponent) },
      {
        path: 'tasks',
        loadComponent: () => import('./components/tasks/tasks.component').then(m => m.TasksComponent)
      },
      { path: 'capacity', loadComponent: () => import('./components/capacity/capacity.component').then(m => m.CapacityComponent) },
      { path: 'settings', loadComponent: () => import('./components/settings/settings.component').then(m => m.SettingsComponent) },
      { path: 'incidentes', loadComponent: () => import('./components/incidents/incidents.component').then(m => m.IncidentsComponent) },
      { path: 'usuarios', canActivate: [permissionGuard], data: { permission: 'USERS_VIEW' }, loadComponent: () => import('./components/users/users.component').then(m => m.UsersComponent) },
      { path: 'perfiles', canActivate: [permissionGuard], data: { permission: 'PROFILES_VIEW' }, loadComponent: () => import('./components/profiles/profiles.component').then(m => m.ProfilesComponent) },
      { path: 'overtime', loadComponent: () => import('./components/overtime/overtime.component').then(m => m.OvertimeComponent) },
      {
        path: 'team',
        loadComponent: () => import('./components/team/team.component').then(m => m.TeamComponent)
      },
      {
        path: 'reminders',
        loadComponent: () => import('./components/reminders/reminders.component').then(m => m.RemindersComponent)
      },
      // Direcciones antiguas o mal escritas vuelven al inicio en vez de quedar en blanco.
      { path: '**', redirectTo: 'dashboard' }
    ]
  }
];
