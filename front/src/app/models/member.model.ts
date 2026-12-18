export interface Member {
  id: number;
  name: string;
  email: string;
  role?: string;
  createdAt: string;
  projectNames: string[];
  active: boolean;
}

export interface MemberUsage {
  projectNames: string[];
  futureAssignments: number;
  deletable: boolean;
}

export interface MemberRequest {
  name: string;
  email: string;
  role?: string;
}
