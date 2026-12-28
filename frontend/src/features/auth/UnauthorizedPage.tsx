import { Link } from "react-router-dom";
import { ArrowLeft, ShieldAlert } from "lucide-react";
import { getDefaultDashboardForRole, useAuth } from "@/auth/AuthContext";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { Button } from "@/components/ui/button";

export function UnauthorizedPage() {
  const { user } = useAuth();
  const fallbackRoute = user ? getDefaultDashboardForRole(user.role) : "/login";

  return (
    <div className="space-y-8">
      <PageHeader
        eyebrow="403 · Access Restricted"
        title="Permission Required"
        description="Your signed-in role does not grant access to this section of IntelliHire."
      />
      <EmptyState
        icon={ShieldAlert}
        title="Role Authorization Enforced"
        description="Candidate, Recruiter, and Admin workspaces are strictly isolated both in client routes and on the Spring Security backend."
        action={
          <Button asChild>
            <Link to={fallbackRoute}>
              <ArrowLeft className="h-4 w-4" />
              Return to My Workspace
            </Link>
          </Button>
        }
      />
    </div>
  );
}
