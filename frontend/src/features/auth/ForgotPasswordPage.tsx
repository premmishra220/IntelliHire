import { useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import { useForm } from "react-hook-form";
import { Link } from "react-router-dom";
import { toast } from "sonner";
import { authApi } from "@/api/auth";
import { extractApiErrorMessage } from "@/api/client";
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
import { forgotPasswordSchema, type ForgotPasswordFormValues } from "@/features/auth/schemas";

export function ForgotPasswordPage() {
  const [submittedMessage, setSubmittedMessage] = useState<string | null>(null);
  const [apiError, setApiError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<ForgotPasswordFormValues>({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: { email: "" },
  });

  const onSubmit = async (values: ForgotPasswordFormValues) => {
    setApiError(null);
    try {
      const response = await authApi.forgotPassword({ email: values.email.trim() });
      setSubmittedMessage(response.message);
      toast.success("Password reset request submitted");
    } catch (error) {
      const message = extractApiErrorMessage(error, "Unable to process password reset request");
      setApiError(message);
      toast.error(message);
    }
  };

  return (
    <Card>
      <CardHeader className="space-y-1.5">
        <CardTitle className="text-lg">Reset your password</CardTitle>
        <CardDescription>
          Enter your registered email address to receive password reset instructions.
        </CardDescription>
      </CardHeader>

      <form onSubmit={handleSubmit(onSubmit)} noValidate>
        <CardContent className="space-y-4">
          {apiError && (
            <div
              role="alert"
              className="rounded-md border border-red-900/70 bg-red-950/40 px-3 py-2.5 text-sm text-red-200"
            >
              {apiError}
            </div>
          )}

          {submittedMessage && (
            <div className="rounded-md border border-emerald-800/70 bg-emerald-950/40 px-3 py-2.5 text-sm text-emerald-200">
              <p>{submittedMessage}</p>
              <Link
                to="/reset-password"
                className="mt-1.5 inline-block text-xs font-medium text-foreground underline underline-offset-4"
              >
                Already have your reset token? Continue to reset password
              </Link>
            </div>
          )}

          <div className="space-y-1.5">
            <Label htmlFor="forgot-email">Email Address</Label>
            <Input
              id="forgot-email"
              type="email"
              autoComplete="email"
              placeholder="Enter your email address"
              {...register("email")}
            />
            {errors.email && (
              <p className="text-xs text-red-400">{errors.email.message}</p>
            )}
          </div>
        </CardContent>

        <CardFooter className="flex flex-col gap-3 pt-2">
          <Button type="submit" className="w-full" disabled={isSubmitting}>
            {isSubmitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Sending instructions...
              </>
            ) : (
              "Send reset instructions"
            )}
          </Button>

          <p className="text-center text-xs text-muted-foreground">
            Remember your password?{" "}
            <Link to="/login" className="font-medium text-foreground hover:underline">
              Sign in
            </Link>
          </p>
        </CardFooter>
      </form>
    </Card>
  );
}
