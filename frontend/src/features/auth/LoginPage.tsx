import { useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import axios from "axios";
import { Eye, EyeOff, Loader2 } from "lucide-react";
import { useForm } from "react-hook-form";
import { Link, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { toast } from "sonner";
import { extractApiErrorMessage } from "@/api/client";
import { getDefaultDashboardForRole, useAuth } from "@/auth/AuthContext";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { loginSchema, type LoginFormValues } from "@/features/auth/schemas";

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const [showPassword, setShowPassword] = useState(false);
  const [apiError, setApiError] = useState<string | null>(null);
  const [unverifiedEmail, setUnverifiedEmail] = useState<string | null>(null);

  const prefilledEmail = searchParams.get("email") ?? "";

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      email: prefilledEmail,
      password: "",
    },
  });

  const onSubmit = async (values: LoginFormValues) => {
    setApiError(null);
    setUnverifiedEmail(null);

    try {
      const response = await login({
        email: values.email.trim(),
        password: values.password,
      });

      toast.success(`Signed in as ${response.user.fullName}`);
      const fromPath = (location.state as { from?: { pathname?: string } } | null)?.from?.pathname;
      const target =
        fromPath && !["/login", "/register", "/unauthorized"].includes(fromPath)
          ? fromPath
          : getDefaultDashboardForRole(response.user.role);
      navigate(target, { replace: true });
    } catch (error) {
      const message = extractApiErrorMessage(error, "Unable to sign in with these credentials");
      setApiError(message);

      if (
        axios.isAxiosError(error) &&
        error.response?.status === 403 &&
        message.toLowerCase().includes("not verified")
      ) {
        setUnverifiedEmail(values.email.trim());
      }
      toast.error(message);
    }
  };

  return (
    <Card>
      <CardHeader className="space-y-1.5">
        <CardTitle className="text-lg">Sign in to IntelliHire</CardTitle>
        <CardDescription>
          Enter your credentials to continue to your workspace.
        </CardDescription>
      </CardHeader>

      <form onSubmit={handleSubmit(onSubmit)} noValidate>
        <CardContent className="space-y-4">
          {apiError && (
            <div
              role="alert"
              className="rounded-md border border-red-900/70 bg-red-950/40 px-3 py-2.5 text-sm text-red-200"
            >
              <p>{apiError}</p>
              {unverifiedEmail && (
                <Link
                  to={`/verify-email?email=${encodeURIComponent(unverifiedEmail)}`}
                  className="mt-1.5 inline-block text-xs font-medium text-indigo-300 underline-offset-4 hover:underline"
                >
                  Verify your email address
                </Link>
              )}
            </div>
          )}

          <div className="space-y-1.5">
            <Label htmlFor="login-email">Email Address</Label>
            <Input
              id="login-email"
              type="email"
              autoComplete="email"
              placeholder="Enter your email address"
              {...register("email")}
            />
            {errors.email && (
              <p className="text-xs text-red-400">{errors.email.message}</p>
            )}
          </div>

          <div className="space-y-1.5">
            <div className="flex items-center justify-between">
              <Label htmlFor="login-password">Password</Label>
              <Link
                to="/forgot-password"
                className="text-xs text-muted-foreground hover:text-foreground hover:underline"
              >
                Forgot password?
              </Link>
            </div>
            <div className="relative">
              <Input
                id="login-password"
                type={showPassword ? "text" : "password"}
                autoComplete="current-password"
                placeholder="Enter your password"
                className="pr-9"
                {...register("password")}
              />
              <button
                type="button"
                aria-label={showPassword ? "Hide password" : "Show password"}
                onClick={() => setShowPassword((prev) => !prev)}
                className="absolute right-2.5 top-2 rounded p-0.5 text-muted-foreground hover:text-foreground"
              >
                {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
            {errors.password && (
              <p className="text-xs text-red-400">{errors.password.message}</p>
            )}
          </div>
        </CardContent>

        <CardFooter className="flex flex-col gap-3.5 pt-2">
          <Button type="submit" className="w-full" disabled={isSubmitting}>
            {isSubmitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Signing in...
              </>
            ) : (
              "Sign in"
            )}
          </Button>

          <div className="flex w-full items-center justify-between text-xs text-muted-foreground">
            <span>
              No account yet?{" "}
              <Link to="/register" className="font-medium text-foreground hover:underline">
                Create account
              </Link>
            </span>
            <Link to="/verify-email" className="hover:text-foreground hover:underline">
              Verify email
            </Link>
          </div>
        </CardFooter>
      </form>
    </Card>
  );
}
