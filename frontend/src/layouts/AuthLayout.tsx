import { Link, Outlet } from "react-router-dom";
import { BrandMark } from "@/components/common/BrandMark";

const WORKSPACE_PILLARS = [
  {
    title: "Candidate Workspace",
    detail: "Manage PDF and DOCX resumes, track hiring stages, and prepare with role-specific question rubrics.",
  },
  {
    title: "Recruiter Workbench",
    detail: "Evaluate applicants using deterministic skill matching, semantic ranking, and structured shortlists.",
  },
  {
    title: "Platform Governance",
    detail: "Monitor user accounts, moderation queues, embedding readiness, and immutable audit logs.",
  },
];

export function AuthLayout() {
  return (
    <div className="min-h-screen bg-background text-foreground lg:grid lg:grid-cols-[1.05fr_1fr]">
      <aside className="hidden border-r border-border bg-[#0b0b0e] px-10 py-9 lg:flex lg:flex-col lg:justify-between">
        <div className="flex items-center justify-between">
          <Link to="/login" className="transition-opacity hover:opacity-85">
            <BrandMark />
          </Link>
          <span className="text-xs font-medium text-zinc-500">Recruitment Operations</span>
        </div>

        <div className="my-auto max-w-md space-y-8">
          <div className="space-y-3">
            <p className="text-xs font-medium tracking-[0.06em] uppercase text-zinc-500">
              Unified Hiring Platform
            </p>
            <h1 className="text-2xl font-semibold tracking-[-0.025em] text-zinc-100">
              Structured hiring intelligence for modern engineering teams.
            </h1>
            <p className="text-sm leading-relaxed text-zinc-400">
              Deterministic resume scoring, vector similarity retrieval, and role-scoped workflows built into a single operational console.
            </p>
          </div>

          <div className="divide-y divide-border border-y border-border">
            {WORKSPACE_PILLARS.map((item) => (
              <div key={item.title} className="py-3.5">
                <p className="text-xs font-semibold text-zinc-200">{item.title}</p>
                <p className="mt-1 text-xs leading-relaxed text-zinc-400">{item.detail}</p>
              </div>
            ))}
          </div>
        </div>

        <div className="flex items-center justify-between text-xs text-zinc-500">
          <span>Role-Based Access Control</span>
          <span className="font-mono text-[11px] text-zinc-600">JWT · RBAC</span>
        </div>
      </aside>

      <div className="flex min-h-screen flex-col justify-between px-4 py-6 sm:px-8 lg:px-12">
        <header className="mx-auto flex w-full max-w-[400px] items-center justify-between lg:hidden">
          <Link to="/login" className="transition-opacity hover:opacity-85">
            <BrandMark />
          </Link>
          <span className="text-xs text-zinc-500">Workspace Access</span>
        </header>

        <main className="mx-auto flex w-full max-w-[400px] flex-1 flex-col justify-center py-8">
          <Outlet />
        </main>

        <footer className="mx-auto flex w-full max-w-[400px] items-center justify-between border-t border-border/70 pt-4 text-xs text-zinc-500">
          <span>IntelliHire</span>
          <span>Encrypted Session</span>
        </footer>
      </div>
    </div>
  );
}
