import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Briefcase, RefreshCw, Users } from "lucide-react";
import { toast } from "sonner";
import { extractApiErrorMessage } from "@/api/client";
import { dashboardApi } from "@/api/dashboard";
import { useAuth } from "@/auth/AuthContext";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationControls } from "@/components/common/PaginationControls";
import { StatCard } from "@/components/common/StatCard";
import { StatusBadge } from "@/components/common/StatusBadge";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatShortDate } from "@/lib/utils";
import type { Role } from "@/types/api";

export function AdminDashboardPage() {
  const { user: currentAdmin } = useAuth();
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState<"overview" | "users">("overview");
  const [userKeyword, setUserKeyword] = useState("");
  const [userRoleFilter, setUserRoleFilter] = useState<"ALL" | Role>("ALL");
  const [userEnabledFilter, setUserEnabledFilter] = useState<"ALL" | "ENABLED" | "DISABLED">("ALL");
  const [userPage, setUserPage] = useState(0);

  const dashboardQuery = useQuery({
    queryKey: ["admin-dashboard"],
    queryFn: dashboardApi.getAdminDashboard,
  });

  const usersQuery = useQuery({
    queryKey: ["admin-users", userKeyword, userRoleFilter, userEnabledFilter, userPage],
    queryFn: () =>
      dashboardApi.getAdminUsers({
        keyword: userKeyword.trim() || undefined,
        role: userRoleFilter === "ALL" ? undefined : userRoleFilter,
        enabled:
          userEnabledFilter === "ALL" ? undefined : userEnabledFilter === "ENABLED",
        page: userPage,
        size: 10,
      }),
    enabled: Boolean(dashboardQuery.data) && activeTab === "users",
  });

  const toggleUserStatusMutation = useMutation({
    mutationFn: ({ userId, enabled }: { userId: number; enabled: boolean }) =>
      dashboardApi.updateAdminUserStatus(userId, enabled),
    onSuccess: () => {
      toast.success("User status updated");
      queryClient.invalidateQueries({ queryKey: ["admin-users"] });
      queryClient.invalidateQueries({ queryKey: ["admin-dashboard"] });
    },
    onError: (error) => {
      toast.error(extractApiErrorMessage(error, "Unable to update user status"));
    },
  });

  if (dashboardQuery.isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-16 w-full" />
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
        </div>
        <Skeleton className="h-64 w-full" />
      </div>
    );
  }

  if (dashboardQuery.isError || !dashboardQuery.data) {
    return (
      <div className="space-y-6">
        <PageHeader title="Platform Governance" />
        <EmptyState
          icon={RefreshCw}
          title="Unable to load admin dashboard"
          description={extractApiErrorMessage(dashboardQuery.error)}
          action={
            <Button variant="outline" onClick={() => dashboardQuery.refetch()}>
              <RefreshCw className="h-4 w-4" />
              Retry
            </Button>
          }
        />
      </div>
    );
  }

  const { statistics, recentUsers, recentApplications, recentJobs } = dashboardQuery.data;
  const pagedUsers = usersQuery.data;

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Administration"
        title="Platform Governance Dashboard"
        description={`${statistics.enabledUsers} of ${statistics.totalUsers} accounts active across ${statistics.totalRecruiters} recruiters and ${statistics.totalCandidates} candidates.`}
        actions={
          <div className="flex items-center gap-2">
            <Button
              variant={activeTab === "overview" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("overview")}
            >
              Overview
            </Button>
            <Button
              variant={activeTab === "users" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("users")}
            >
              Users Directory
            </Button>
          </div>
        }
      />

      <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          label="Total Users"
          value={statistics.totalUsers}
          hint={`${statistics.recruiterUsers} recruiters · ${statistics.candidateUsers} candidates`}
        />
        <StatCard
          label="Job Postings"
          value={statistics.totalJobs}
          hint={`${statistics.activeJobs} active · ${statistics.inactiveJobs} paused`}
        />
        <StatCard
          label="Applications"
          value={statistics.totalApplications}
          hint={`${statistics.interviewCount} interviews · ${statistics.selectedCount} selected`}
        />
        <StatCard
          label="Stored Resumes"
          value={statistics.totalResumes}
          hint={`${statistics.totalCandidates} candidate profiles`}
        />
      </section>

      {activeTab === "overview" ? (
        <section className="grid gap-6 lg:grid-cols-2">
          <div className="rounded-lg border border-border bg-card">
            <div className="border-b border-border px-5 py-4">
              <h2 className="text-base font-semibold text-foreground">Recent Registrations</h2>
              <p className="text-sm text-muted-foreground">
                Newest accounts created on the platform.
              </p>
            </div>
            {recentUsers.length === 0 ? (
              <div className="p-6">
                <EmptyState
                  icon={Users}
                  title="No registered users"
                  description="New user registrations will appear here."
                />
              </div>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>User</TableHead>
                    <TableHead>Role</TableHead>
                    <TableHead>Verification</TableHead>
                    <TableHead>Joined</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {recentUsers.map((account) => (
                    <TableRow key={account.id}>
                      <TableCell>
                        <div className="font-medium text-foreground">{account.fullName}</div>
                        <div className="text-xs text-muted-foreground">{account.email}</div>
                      </TableCell>
                      <TableCell>
                        <StatusBadge status={account.role} />
                      </TableCell>
                      <TableCell>
                        <Badge variant={account.emailVerified ? "success" : "warning"}>
                          {account.emailVerified ? "Verified" : "Pending"}
                        </Badge>
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {formatShortDate(account.createdAt)}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </div>

          <div className="rounded-lg border border-border bg-card">
            <div className="border-b border-border px-5 py-4">
              <h2 className="text-base font-semibold text-foreground">Recent Applications</h2>
              <p className="text-sm text-muted-foreground">
                {recentJobs.length} recent jobs · {recentApplications.length} recent submissions.
              </p>
            </div>
            {recentApplications.length === 0 ? (
              <div className="p-6">
                <EmptyState
                  icon={Briefcase}
                  title="No recent application activity"
                  description="Submitted applications across jobs will appear here."
                />
              </div>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Candidate</TableHead>
                    <TableHead>Role</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Date</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {recentApplications.map((app) => (
                    <TableRow key={app.id}>
                      <TableCell className="font-medium text-foreground">
                        {app.candidateName}
                      </TableCell>
                      <TableCell className="text-muted-foreground">
                        {app.jobTitle} ({app.companyName})
                      </TableCell>
                      <TableCell>
                        <StatusBadge status={app.status} />
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {formatShortDate(app.appliedAt)}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </div>
        </section>
      ) : (
        <section className="rounded-lg border border-border bg-card">
          <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-foreground">Users Directory</h2>
              <p className="text-sm text-muted-foreground">
                Search accounts, inspect verification status, and manage account access.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Input
                aria-label="Search users"
                placeholder="Search name or email..."
                value={userKeyword}
                onChange={(e) => {
                  setUserKeyword(e.target.value);
                  setUserPage(0);
                }}
                className="h-8 w-48 text-xs"
              />
              <select
                aria-label="Filter role"
                value={userRoleFilter}
                onChange={(e) => {
                  setUserRoleFilter(e.target.value as "ALL" | Role);
                  setUserPage(0);
                }}
                className="h-8 rounded-md border border-input bg-[#0d1016] px-2.5 text-xs text-foreground"
              >
                <option value="ALL">All Roles</option>
                <option value="CANDIDATE">Candidate</option>
                <option value="RECRUITER">Recruiter</option>
                <option value="ADMIN">Admin</option>
              </select>
              <select
                aria-label="Filter account status"
                value={userEnabledFilter}
                onChange={(e) => {
                  setUserEnabledFilter(e.target.value as "ALL" | "ENABLED" | "DISABLED");
                  setUserPage(0);
                }}
                className="h-8 rounded-md border border-input bg-[#0d1016] px-2.5 text-xs text-foreground"
              >
                <option value="ALL">All Accounts</option>
                <option value="ENABLED">Enabled</option>
                <option value="DISABLED">Disabled</option>
              </select>
            </div>
          </div>

          {usersQuery.isLoading ? (
            <div className="p-5">
              <Skeleton className="h-44 w-full" />
            </div>
          ) : !pagedUsers || pagedUsers.content.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Users}
                title="No matching users"
                description="Adjust your search or role filters to view user accounts."
              />
            </div>
          ) : (
            <>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>User</TableHead>
                    <TableHead>Role</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Email</TableHead>
                    <TableHead className="text-right">Access</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {pagedUsers.content.map((account) => {
                    const isSelf = currentAdmin?.id === account.id;
                    return (
                      <TableRow key={account.id}>
                        <TableCell>
                          <div className="font-medium text-foreground">{account.fullName}</div>
                          <div className="text-xs text-muted-foreground">{account.email}</div>
                        </TableCell>
                        <TableCell>
                          <StatusBadge status={account.role} />
                        </TableCell>
                        <TableCell>
                          <Badge variant={account.enabled ? "success" : "destructive"}>
                            {account.enabled ? "Enabled" : "Disabled"}
                          </Badge>
                        </TableCell>
                        <TableCell>
                          <Badge variant={account.emailVerified ? "secondary" : "warning"}>
                            {account.emailVerified ? "Verified" : "Unverified"}
                          </Badge>
                        </TableCell>
                        <TableCell className="text-right">
                          <Button
                            variant="outline"
                            size="sm"
                            disabled={isSelf || toggleUserStatusMutation.isPending}
                            onClick={() =>
                              toggleUserStatusMutation.mutate({
                                userId: account.id,
                                enabled: !account.enabled,
                              })
                            }
                          >
                            {isSelf ? "Current Admin" : account.enabled ? "Disable" : "Enable"}
                          </Button>
                        </TableCell>
                      </TableRow>
                    );
                  })}
                </TableBody>
              </Table>
              <PaginationControls
                page={pagedUsers.page}
                totalPages={pagedUsers.totalPages}
                totalElements={pagedUsers.totalElements}
                onPageChange={setUserPage}
              />
            </>
          )}
        </section>
      )}
    </div>
  );
}
