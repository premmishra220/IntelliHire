import { useMemo, useState } from "react";
import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router-dom";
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
  section: string;
  icon: typeof LayoutDashboard;
  end?: boolean;
  roles: Role[];
}

const ROLE_NAV_ITEMS: NavItem[] = [
  {
    label: "Dashboard",
    to: "/candidate",
    section: "Workspace",
    icon: LayoutDashboard,
    end: true,
    roles: ["CANDIDATE"],
  },
  {
    label: "Dashboard",
    to: "/recruiter",
    section: "Recruitment",
    icon: Briefcase,
    end: true,
    roles: ["RECRUITER"],
  },
  {
    label: "Rankings",
    to: "/recruiter/rankings",
    section: "Recruitment",
    icon: Award,
    roles: ["RECRUITER"],
  },
  {
    label: "Matching",
    to: "/recruiter/matching",
    section: "Recruitment",
    icon: GitCompare,
    roles: ["RECRUITER"],
  },
  {
    label: "Candidates",
    to: "/recruiter/candidates",
    section: "Recruitment",
    icon: Users,
    roles: ["RECRUITER"],
  },
  {
    label: "Overview",
    to: "/admin",
    section: "Administration",
    icon: Shield,
    end: true,
    roles: ["ADMIN"],
  },
  {
    label: "Moderation",
    to: "/admin/moderation",
    section: "Administration",
    icon: ShieldAlert,
    roles: ["ADMIN"],
  },
  {
    label: "Audit Trail",
    to: "/admin/audit-logs",
    section: "Administration",
    icon: FileSearch,
    roles: ["ADMIN"],
  },
  {
    label: "AI Assistant",
    to: "/ai",
    section: "Intelligence",
    icon: MessageSquare,
    end: true,
    roles: ["CANDIDATE", "RECRUITER", "ADMIN"],
  },
  {
    label: "Interview Prep",
    to: "/ai/interview",
    section: "Intelligence",
    icon: ClipboardList,
    roles: ["CANDIDATE", "RECRUITER", "ADMIN"],
  },
  {
    label: "Vector Search",
    to: "/ai/search",
    section: "Intelligence",
    icon: Database,
    roles: ["CANDIDATE", "RECRUITER", "ADMIN"],
  },
];

function getInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) {
    return "IH";
  }
  if (parts.length === 1) {
    return parts[0].slice(0, 2).toUpperCase();
  }
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

export function AppShell() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const { user, isAuthenticated, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const homePath = user ? getDefaultDashboardForRole(user.role) : "/login";

  const visibleNavItems = useMemo(() => {
    if (!user) {
      return [];
    }
    return ROLE_NAV_ITEMS.filter((item) => item.roles.includes(user.role));
  }, [user]);

  const navSections = useMemo(() => {
    const groups = new Map<string, NavItem[]>();
    for (const item of visibleNavItems) {
      const existing = groups.get(item.section);
      if (existing) {
        existing.push(item);
      } else {
        groups.set(item.section, [item]);
      }
    }
    return Array.from(groups.entries());
  }, [visibleNavItems]);

  const activeNavItem = useMemo(() => {
    return visibleNavItems.find((item) =>
      item.end
        ? location.pathname === item.to
        : location.pathname === item.to || location.pathname.startsWith(`${item.to}/`)
    );
  }, [location.pathname, visibleNavItems]);

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const navContent = (
    <div className="flex h-full flex-col justify-between px-3 py-4">
      <div className="space-y-6">
        <div className="flex items-center justify-between px-2.5 pt-0.5">
          <Link to={homePath} onClick={() => setMobileOpen(false)}>
            <BrandMark />
          </Link>
        </div>

        <nav className="space-y-5" aria-label="Primary navigation">
          {navSections.map(([sectionTitle, items]) => (
            <div key={sectionTitle} className="space-y-1">
              <p className="px-2.5 pb-1 text-[11px] font-medium tracking-[0.06em] uppercase text-zinc-500">
                {sectionTitle}
              </p>
              {items.map((item) => {
                const Icon = item.icon;
                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    onClick={() => setMobileOpen(false)}
                    className={({ isActive }) =>
                      cn(
                        "relative flex items-center gap-2.5 rounded-md px-2.5 py-1.5 text-[13px] font-medium transition-colors",
                        isActive
                          ? "bg-white/[0.07] text-zinc-100 before:absolute before:left-0 before:top-1.5 before:bottom-1.5 before:w-0.5 before:rounded-full before:bg-zinc-200"
                          : "text-zinc-400 hover:bg-white/[0.035] hover:text-zinc-200"
                      )
                    }
                  >
                    <Icon className="h-4 w-4 shrink-0 opacity-85" />
                    <span>{item.label}</span>
                  </NavLink>
                );
              })}
            </div>
          ))}
        </nav>
      </div>

      {user && (
        <div className="space-y-3">
          <Separator />
          <div className="flex items-center gap-2.5 rounded-md px-2 py-1.5">
            <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md border border-white/10 bg-zinc-900 text-xs font-semibold text-zinc-200">
              {getInitials(user.fullName)}
            </div>
            <div className="min-w-0 flex-1">
              <div className="flex items-center justify-between gap-1.5">
                <p className="truncate text-xs font-medium text-zinc-100">{user.fullName}</p>
              </div>
              <p className="truncate text-[11px] text-zinc-500">{user.email}</p>
            </div>
          </div>
          <div className="px-2">
            <StatusBadge status={user.role} />
          </div>
        </div>
      )}
    </div>
  );

  return (
    <div className="flex min-h-screen bg-background text-foreground">
      <aside className="hidden w-60 shrink-0 border-r border-border bg-[#0b0b0f] lg:block">
        <div className="sticky top-0 h-screen overflow-y-auto">{navContent}</div>
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div className="fixed inset-0 bg-black/70 backdrop-blur-xs" onClick={() => setMobileOpen(false)} />
          <aside className="relative z-10 w-60 border-r border-border bg-[#0b0b0f]">
            <Button
              variant="ghost"
              size="icon"
              aria-label="Close navigation menu"
              className="absolute right-2 top-3"
              onClick={() => setMobileOpen(false)}
            >
              <X className="h-4 w-4" />
            </Button>
            {navContent}
          </aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-13 items-center justify-between border-b border-border bg-background/85 px-4 backdrop-blur-md sm:px-6 lg:px-8">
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
            <div className="hidden items-center gap-2 text-xs lg:flex">
              <span className="text-zinc-500">
                {activeNavItem ? activeNavItem.section : "Workspace"}
              </span>
              <span className="text-zinc-700">/</span>
              <span className="font-medium text-zinc-200">
                {activeNavItem ? activeNavItem.label : user ? user.fullName : "IntelliHire"}
              </span>
            </div>
          </div>

          <div className="flex items-center gap-2.5">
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

        <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-7 sm:px-6 lg:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
