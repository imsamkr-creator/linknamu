type LinkCardProps = {
  title: string;
  url: string;
};

export default function LinkCard({ title, url }: LinkCardProps) {
  // mailto: 같은 링크는 새 탭으로 열면 빈 탭만 남으므로, 웹 주소일 때만 새 탭으로 엽니다.
  const isWeb = /^https?:\/\//.test(url);
  return (
    <a
      href={url}
      {...(isWeb && { target: "_blank", rel: "noopener noreferrer" })}
      className={[
        // 글래스모피즘: 반투명 흰 배경 + 배경 블러 + 얇은 밝은 테두리
        "block w-full rounded-2xl border border-white/70 bg-white/45 px-6 py-[18px] text-center text-[15px] font-semibold backdrop-blur-xl",
        "shadow-[inset_0_1px_0_rgba(255,255,255,0.6),0_8px_24px_-14px_rgba(120,60,30,0.35)]",
        // 절제된 호버: 살짝 밝아지고 1px만 떠오름
        "transition duration-200 ease-out hover:-translate-y-px hover:bg-white/60 hover:shadow-[inset_0_1px_0_rgba(255,255,255,0.7),0_12px_28px_-14px_rgba(120,60,30,0.4)] active:translate-y-0",
        "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-orange-400",
        "dark:border-white/10 dark:bg-white/[0.06] dark:shadow-[inset_0_1px_0_rgba(255,255,255,0.06),0_8px_24px_-14px_rgba(0,0,0,0.6)] dark:hover:bg-white/10",
      ].join(" ")}
    >
      {title}
    </a>
  );
}
