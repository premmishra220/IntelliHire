import { useEffect, useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import { useForm } from "react-hook-form";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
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
import { verifyEmailSchema, type VerifyEmailFormValues } from "@/features/auth/schemas";

const OTP_RESEND_COOLDOWN_SECONDS = 60;

export function VerifyEmailPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const initialEmail = searchParams.get("email") ?? "";
  const sentJustNow = searchParams.get("sent") === "1";

  const [cooldownSeconds, setCooldownSeconds] = useState(
    sentJustNow ? OTP_RESEND_COOLDOWN_SECONDS : 0
  );
  const [isResending, setIsResending] = useState(false);
  const [apiError, setApiError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    getValues,
    trigger,
    formState: { errors, isSubmitting },
  } = useForm<VerifyEmailFormValues>({
    resolver: zodResolver(verifyEmailSchema),
    defaultValues: {
      email: initialEmail,
      otp: "",
    },
  });

  useEffect(() => {
    if (cooldownSeconds <= 0) {
      return;
    }
    const timer = window.setInterval(() => {
      setCooldownSeconds((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [cooldownSeconds]);

  const onSubmit = async (values: VerifyEmailFormValues) => {
    setApiError(null);
    try {
      const result = await authApi.verifyEmail({
        email: values.email.trim(),
        otp: values.otp.trim(),
      });
      toast.success(result.message || "Email verified successfully. You may now sign in.");
      navigate(`/login?email=${encodeURIComponent(values.email.trim())}`, { replace: true });
    } catch (error) {
      const message = extractApiErrorMessage(error, "OTP verification failed");
      setApiError(message);
      toast.error(message);
    }
  };

  const handleResendOtp = async () => {
    setApiError(null);
    const emailValid = await trigger("email");
    if (!emailValid) {
      return;
    }

    const email = getValues("email").trim();
    setIsResending(true);
    try {
      const result = await authApi.resendOtp({ email });
      setCooldownSeconds(OTP_RESEND_COOLDOWN_SECONDS);
      toast.success(result.message || "A new verification code has been sent to your email.");
    } catch (error) {
      const message = extractApiErrorMessage(error, "Unable to resend verification code");
      setApiError(message);
      toast.error(message);
    } finally {
      setIsResending(false);
    }
  };

  return (
    <Card>
      <CardHeader className="space-y-1.5">
        <CardTitle className="text-lg">Verify your email</CardTitle>
        <CardDescription>
          Enter the 6-digit verification code sent to your email address.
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

          <div className="space-y-1.5">
            <Label htmlFor="verify-email">Email Address</Label>
            <Input
              id="verify-email"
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
            <Label htmlFor="verify-otp">Verification Code</Label>
            <Input
              id="verify-otp"
              type="text"
              inputMode="numeric"
              maxLength={6}
              autoComplete="one-time-code"
              placeholder="Enter 6-digit code"
              className="font-mono tracking-[0.2em]"
              {...register("otp")}
            />
            {errors.otp && (
              <p className="text-xs text-red-400">{errors.otp.message}</p>
            )}
          </div>
        </CardContent>

        <CardFooter className="flex flex-col gap-3 pt-2">
          <Button type="submit" className="w-full" disabled={isSubmitting}>
            {isSubmitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Verifying...
              </>
            ) : (
              "Verify Email"
            )}
          </Button>

          <Button
            type="button"
            variant="outline"
            className="w-full"
            disabled={isResending || cooldownSeconds > 0}
            onClick={handleResendOtp}
          >
            {isResending ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Sending code...
              </>
            ) : cooldownSeconds > 0 ? (
              `Resend OTP in ${cooldownSeconds}s`
            ) : (
              "Resend OTP"
            )}
          </Button>

          <p className="pt-1 text-center text-xs text-muted-foreground">
            Back to{" "}
            <Link to="/login" className="font-medium text-foreground hover:underline">
              Sign in
            </Link>
          </p>
        </CardFooter>
      </form>
    </Card>
  );
}
