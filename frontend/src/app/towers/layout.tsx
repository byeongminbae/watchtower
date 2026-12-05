import { RequireAuth } from "@/components/common/require-auth";
import { requireServerSession } from "@/lib/server/session";

export default async function TowersLayout({ children }: { readonly children: React.ReactNode }) {
  await requireServerSession();
  return <RequireAuth>{children}</RequireAuth>;
}
