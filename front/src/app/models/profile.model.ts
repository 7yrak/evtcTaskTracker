export interface Profile {
  id: number;
  code: string;
  name: string;
  description: string | null;
  /** Perfil de sistema: no se elimina ni se renombra. */
  system: boolean;
  permissions: string[];
  userCount: number;
  /** Lo calcula el servidor para quien consulta: puede asignarlo a un usuario / editarlo / eliminarlo. */
  assignable: boolean;
  editable: boolean;
  deletable: boolean;
  updatedAt: string;
}

export interface PermissionAction { action: string; label: string; permission: string; }
export interface PermissionModule { module: string; label: string; actions: PermissionAction[]; }
export interface PermissionCatalog { modules: PermissionModule[]; }

export interface ProfileRequest { name: string; description: string; permissions: string[]; }

/** Columnas de la matriz, en el orden en que se muestran. */
export const ACTION_COLUMNS: { action: string; label: string }[] = [
  { action: 'VIEW', label: 'Ver' }, { action: 'CREATE', label: 'Crear' }, { action: 'EDIT', label: 'Editar' },
  { action: 'DELETE', label: 'Eliminar' }, { action: 'BULK', label: 'Acciones masivas' }, { action: 'IMPORT', label: 'Cargar Excel' },
];

/** Permiso que hay que tener para operar en el módulo: `TASKS_EDIT` exige `TASKS_VIEW` si el módulo lo ofrece. */
export function viewPermissionOf(module: PermissionModule, permission: string): string | null {
  const view = module.actions.find(a => a.action === 'VIEW')?.permission ?? null;
  return view && view !== permission ? view : null;
}

/**
 * Aplica un cambio en la matriz manteniendo la coherencia: marcar una acción marca «Ver» del módulo y desmarcar «Ver»
 * desmarca las demás. Devuelve un conjunto nuevo.
 */
export function togglePermission(current: ReadonlySet<string>, module: PermissionModule, permission: string, on: boolean): Set<string> {
  const next = new Set(current);
  const view = viewPermissionOf(module, permission);
  if (on) {
    next.add(permission);
    if (view) next.add(view);
  } else {
    next.delete(permission);
    if (!view) module.actions.forEach(a => next.delete(a.permission));
  }
  return next;
}
