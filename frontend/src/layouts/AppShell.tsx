import { useMemo, useState } from "react";
import { Link, NavLink, Outlet, useNavigate } from "react-router-dom";
import {
  Award,
  Briefcase,
  ClipboardList,
  Database,
  FileSearch,
  GitCompare,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageSquare,
  Shield,
  ShieldAlert,
  Users,
  X,
} from "lucide-react";
import { getDefaultDashboardForRole, useAuth } from "@/auth/AuthContext";
import { BrandMark } from "@/components/common/BrandMark";
import { StatusBadge } from "@/components/common/StatusBadge";
import { Button } from "@/components/ui/button";
import { Separator } from "@/components/ui/separator";
import { cn } from "@/lib/utils";
import type { Role } from "@/types/api";

interface NavItem {
  label: string;
  to: string;
  icon: typeof LayoutDashboard;
  end?: boolean;
  roles: Role[];
}

const ROLE_NAV_ITEMS: NavItem[] = [
  { label: "Dashboard", to: "/candidate", icon: LayoutDashboard, end: true, roles: ["CANDIDATE"] },
  { label: "Dashboard", to: "/recruiter", icon: Briefcase, end: true, roles: ["RECRUITER"] },
  { label: "Rankings", to: "/recruiter/rankings", icon: Award, roles: ["RECRUITER"] },
  { label: "Matching", to: "/recruiter/matching", icon: GitCompare, roles: ["RECRUITER"] },
  { label: "Candidates", to: "/recruiter/candidates", icon: Users, roles: ["RECRUITER"] },
  { label: "Overview", to: "/admin", icon: Shield, end: true, roles: ["ADMIN"] },
  { label: "Moderation", to: "/admin/moderation", icon: ShieldAlert, roles: ["ADMIN"] },
  { label: "Audit Trail", to: "/admin/audit-logs", icon: FileSearch, roles: ["ADMIN"] },
  {
    label: "AI Assistant",
    to: "/ai",
    icon: MessageSquare,
    end: true,
    roles: ["CANDIDATE", "RECRUITER", "ADMIN"],
  },
  {
    label: "Interview Prep",
    to: "/ai/interview",
    icon: ClipboardList,
    roles: ["CANDIDATE", "RECRUITER", "ADMIN"],
  },
  {
    label: "Vector Search",
    to: "/ai/search",
    icon: Database,
    roles: ["CANDIDATE", "RECRUITER", "ADMIN"],
  },
];

export function AppShell() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const { user, isAuthenticated, logout } = useAuth();
  const navigate = useNavigate();

  const homePath = user ? getDefaultDashboardForRole(user.role) : "/login";

  const visibleNavItems = useMemo(() => {
    if (!user) {
      return [];
    }
    return ROLE_NAV_ITEMS.filter((item) => item.roles.includes(user.role));
  }, [user]);

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const navContent = (
    <div className="flex h-full flex-col justify-between p-3.5">
      <div className="space-y-5">
        <div className="px-2 pt-1">
          <Link to={homePath} onClick={() => setMobileOpen(false)}>
            <BrandMark />
          </Link>
        </div>

        <nav className="space-y-1" aria-label="Primary navigation">
          {visibleNavItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={() => setMobileOpen(false)}
                className={({ isActive }) =>
                  cn(
                    "flex items-center gap-2.5 rounded-md px-2.5 py-2 text-sm font-medium transition-colors",
                    isActive
                      ? "bg-secondary text-foreground border border-border"
                      : "text-muted-foreground hover:bg-secondary/50 hover:text-foreground"
                  )
                }
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>
      </div>

      {user && (
        <div className="space-y-3">
          <Separator />
          <div className="px-2 py-1 space-y-1">
            <div className="flex items-center justify-between gap-2">
              <p className="truncate text-xs font-medium text-foreground">{user.fullName}</p>
              <StatusBadge status={user.role} />
            </div>
            <p className="truncate text-xs text-muted-foreground">{user.email}</p>
          </div>
        </div>
      )}
    </div>
  );

  return (
    <div className="flex min-h-screen bg-background text-foreground">
      <aside className="hidden w-60 shrink-0 border-r border-border bg-card lg:block">
        <div className="sticky top-0 h-screen">{navContent}</div>
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div className="fixed inset-0 bg-black/60" onClick={() => setMobileOpen(false)} />
          <aside className="relative z-10 w-60 border-r border-border bg-card">
            <Button
              variant="ghost"
              size="icon"
              aria-label="Close navigation menu"
              className="absolute right-2 top-2.5"
              onClick={() => setMobileOpen(false)}
            >
              <X className="h-4 w-4" />
            </Button>
            {navContent}
          </aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-14 items-center justify-between border-b border-border bg-background px-4 sm:px-6">
          <div className="flex items-center gap-3">
            <Button
              variant="ghost"
              size="icon"
              aria-label="Open navigation menu"
              className="lg:hidden"
              onClick={() => setMobileOpen(true)}
            >
              <Menu className="h-4 w-4" />
            </Button>
            <Link to={homePath} className="lg:hidden">
              <BrandMark />
            </Link>
            <span className="hidden text-sm text-muted-foreground lg:inline">
              {user ? user.fullName : "IntelliHire"}
            </span>
          </div>

          <div className="flex items-center gap-2">
            {isAuthenticated && user ? (
              <Button variant="outline" size="sm" onClick={handleLogout}>
                <LogOut className="h-3.5 w-3.5" />
                Sign out
              </Button>
            ) : (
              <>
                <NavLink to="/login">
                  <Button variant="ghost" size="sm">
                    Sign in
                  </Button>
                </NavLink>
                <NavLink to="/register">
                  <Button size="sm">Create account</Button>
                </NavLink>
              </>
            )}
          </div>
        </header>

        <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-6 sm:px-6 lg:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
