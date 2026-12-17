import TenantClient from "@/components/TenantClient";

export default async function PublicTenantPage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = await params;
  return <TenantClient slug={slug} />;
}
