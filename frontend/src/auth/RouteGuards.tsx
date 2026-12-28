import type { ReactNode } from "react";
import { Navigate, Outlet, useLocation } from "react-router-dom";
import { getDefaultDashboardForRole, useAuth } from "@/auth/AuthContext";
import { BrandMark } from "@/components/common/BrandMark";
import { Skeleton } from "@/components/ui/skeleton";
import type { Role } from "@/types/api";

function SessionLoadingScreen() {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center gap-5 bg-background px-4">
      <BrandMark />
      <div className="w-full max-w-xs space-y-2.5">
        <Skeleton className="h-3 w-full" />
        <Skeleton className="h-3 w-4/5 mx-auto" />
      </div>
      <p className="text-xs text-muted-foreground">Restoring your workspace session...</p>
    </div>
  );
}

/**
 * Blocks unauthenticated visitors and preserves intended target URL for post-login redirect.
 */
export function ProtectedRoute({ children }: { children?: ReactNode }) {
  const { isAuthenticated, isInitializing } = useAuth();
  const location = useLocation();

  if (isInitializing) {
    return <SessionLoadingScreen />;
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  return children ? <>{children}</> : <Outlet />;
}

/**
 * Restricts routes to specific IntelliHire roles after confirming authentication.
 */
export function RoleRoute({
  allowedRoles,
  children,
}: {
  allowedRoles: Role[];
  children?: ReactNode;
}) {
  const { user, isAuthenticated, isInitializing } = useAuth();
  const location = useLocation();

  if (isInitializing) {
    return <SessionLoadingScreen />;
  }

  if (!isAuthenticated || !user) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  if (!allowedRoles.includes(user.role)) {
    return <Navigate to="/unauthorized" state={{ requiredRoles: allowedRoles }} replace />;
  }

  return children ? <>{children}</> : <Outlet />;
}

/**
 * Redirects already-authenticated users away from public auth screens to their role portal.
 */
export function PublicOnlyRoute({ children }: { children?: ReactNode }) {
  const { user, isAuthenticated, isInitializing } = useAuth();

  if (isInitializing) {
    return <SessionLoadingScreen />;
  }

  if (isAuthenticated && user) {
    return <Navigate to={getDefaultDashboardForRole(user.role)} replace />;
  }

  return children ? <>{children}</> : <Outlet />;
}
