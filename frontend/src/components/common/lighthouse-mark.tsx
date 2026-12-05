import Image from "next/image";

export function LighthouseMark({ size = 28 }: { size?: number }) {
  return <Image src="/watchtower-icon.png" width={size} height={size} alt="" className="shrink-0" aria-hidden="true" />;
}
