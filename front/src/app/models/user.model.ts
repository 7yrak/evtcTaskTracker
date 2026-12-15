import { Role } from '../core/auth';

export interface AppUser {
  id: number;
  username: string;
  displayName: string;
  role: Role;
  enabled: boolean;
  createdAt: string;
  lastLoginAt: string | null;
}

export interface CreateUserRequest { username: string; displayName: string; role: Role; password: string; }
export interface UpdateUserRequest { displayName: string; role: Role; enabled: boolean; }

export const ROLE_LABELS: Record<Role, string> = {
  OWNER: 'Propietario', ADMIN: 'Administrador', MEMBER: 'Miembro', VIEWER: 'Solo lectura',
};
