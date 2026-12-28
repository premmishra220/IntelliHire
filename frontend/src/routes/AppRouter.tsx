import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { getDefaultDashboardForRole, useAuth } from "@/auth/AuthContext";
import { ProtectedRoute, PublicOnlyRoute, RoleRoute } from "@/auth/RouteGuards";
import { AdminAuditPage } from "@/features/admin/AdminAuditPage";
import { AdminDashboardPage } from "@/features/admin/AdminDashboardPage";
import { AdminModerationPage } from "@/features/admin/AdminModerationPage";
import { AiWorkspacePage } from "@/features/ai/AiWorkspacePage";
import { InterviewQuestionsPage } from "@/features/ai/InterviewQuestionsPage";
import { VectorSearchPage } from "@/features/ai/VectorSearchPage";
import { ForgotPasswordPage } from "@/features/auth/ForgotPasswordPage";
import { LoginPage } from "@/features/auth/LoginPage";
import { RegisterPage } from "@/features/auth/RegisterPage";
import { ResetPasswordPage } from "@/features/auth/ResetPasswordPage";
import { UnauthorizedPage } from "@/features/auth/UnauthorizedPage";
import { VerifyEmailPage } from "@/features/auth/VerifyEmailPage";
import { CandidateDashboardPage } from "@/features/candidate/CandidateDashboardPage";
import { CandidateSearchPage } from "@/features/recruiter/CandidateSearchPage";
import { JobRankingsPage } from "@/features/recruiter/JobRankingsPage";
import { MatchingPage } from "@/features/recruiter/MatchingPage";
import { RecruiterDashboardPage } from "@/features/recruiter/RecruiterDashboardPage";
import { AppShell } from "@/layouts/AppShell";
import { AuthLayout } from "@/layouts/AuthLayout";

function HomeEntryRedirect() {
  const { user, isAuthenticated, isInitializing } = useAuth();

  if (isInitializing) {
    return null;
  }

  if (isAuthenticated && user) {
    return <Navigate to={getDefaultDashboardForRole(user.role)} replace />;
  }

  return <Navigate to="/login" replace />;
}

export function AppRoutes() {
  return (
    <Routes>
      {/* Entry Point: redirects to Login when signed out, or Role Dashboard when signed in */}
      <Route path="/" element={<HomeEntryRedirect />} />

      {/* Public Authentication Flows */}
      <Route element={<PublicOnlyRoute />}>
        <Route element={<AuthLayout />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/verify-email" element={<VerifyEmailPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="/reset-password" element={<ResetPasswordPage />} />
        </Route>
      </Route>

      {/* Protected Application Shell */}
      <Route element={<AppShell />}>
        <Route element={<ProtectedRoute />}>
          <Route path="/unauthorized" element={<UnauthorizedPage />} />
        </Route>

        <Route element={<RoleRoute allowedRoles={["CANDIDATE"]} />}>
          <Route path="/candidate/*" element={<CandidateDashboardPage />} />
        </Route>

        <Route element={<RoleRoute allowedRoles={["RECRUITER"]} />}>
          <Route path="/recruiter" element={<RecruiterDashboardPage />} />
          <Route path="/recruiter/rankings" element={<JobRankingsPage />} />
          <Route path="/recruiter/matching" element={<MatchingPage />} />
          <Route path="/recruiter/candidates" element={<CandidateSearchPage />} />
          <Route path="/recruiter/*" element={<RecruiterDashboardPage />} />
        </Route>

        <Route element={<RoleRoute allowedRoles={["CANDIDATE", "RECRUITER", "ADMIN"]} />}>
          <Route path="/ai" element={<AiWorkspacePage />} />
          <Route path="/ai/interview" element={<InterviewQuestionsPage />} />
          <Route path="/ai/search" element={<VectorSearchPage />} />
          <Route path="/ai/*" element={<AiWorkspacePage />} />
        </Route>

        <Route element={<RoleRoute allowedRoles={["ADMIN"]} />}>
          <Route path="/admin" element={<AdminDashboardPage />} />
          <Route path="/admin/moderation" element={<AdminModerationPage />} />
          <Route path="/admin/audit-logs" element={<AdminAuditPage />} />
          <Route path="/admin/*" element={<AdminDashboardPage />} />
        </Route>

        <Route path="*" element={<HomeEntryRedirect />} />
      </Route>
    </Routes>
  );
}

export function AppRouter() {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  );
}
