import { Link, Outlet } from "react-router-dom";
import { BrandMark } from "@/components/common/BrandMark";

export function AuthLayout() {
  return (
    <div className="flex min-h-screen flex-col justify-between bg-background px-4 py-6 sm:px-6 lg:px-8">
      <header className="mx-auto flex w-full max-w-5xl items-center justify-between">
        <Link to="/login" className="transition-opacity hover:opacity-85">
          <BrandMark />
        </Link>
        <span className="text-xs text-muted-foreground">Recruitment Platform</span>
      </header>

      <main className="mx-auto flex w-full max-w-[420px] flex-1 flex-col justify-center py-10">
        <Outlet />
      </main>

      <footer className="mx-auto flex w-full max-w-5xl items-center justify-between border-t border-border pt-4 text-xs text-muted-foreground">
        <span>IntelliHire</span>
        <span>Workspace Access</span>
      </footer>
    </div>
  );
}
