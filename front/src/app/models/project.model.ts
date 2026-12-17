export enum ProjectStatus {
  INITIATED = 'INITIATED',
  PLANNING = 'PLANNING',
  IN_PROGRESS = 'IN_PROGRESS',
  ON_HOLD = 'ON_HOLD',
  MONITORING = 'MONITORING',
  COMPLETED = 'COMPLETED',
  CLOSED = 'CLOSED'
}

export interface Project {
  id: number;
  name: string;
  description?: string;
  color: string;
  status: ProjectStatus;
  createdAt: string;
  memberCount: number;
}

export interface ProjectRequest {
  name: string;
  description?: string;
  color?: string;
  status?: ProjectStatus;
}

export interface ProjectDetail {
  project: Project;
  members: import('./member.model').Member[];
  overtime: { id: number; date: string; person: string; hours: number; topic: string; sentToManagement: boolean }[];
}
