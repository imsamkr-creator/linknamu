type ProfileProps = {
  name: string;
  bio: string;
  imageUrl?: string;
};

// 흰 테두리 + 아래로 떨어지는 따뜻한 그림자로 사진이 살짝 떠 보이게 합니다.
const avatarClass =
  "h-28 w-28 rounded-full ring-4 ring-white/80 shadow-[0_2px_4px_rgba(80,40,20,0.08),0_16px_32px_-12px_rgba(120,60,30,0.45)] sm:h-32 sm:w-32 dark:ring-white/10 dark:shadow-[0_16px_32px_-12px_rgba(0,0,0,0.7)]";

export default function Profile({ name, bio, imageUrl }: ProfileProps) {
  return (
    <section className="flex flex-col items-center text-center">
      {imageUrl ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={imageUrl}
          alt={`${name} 프로필 사진`}
          width={128}
          height={128}
          className={`${avatarClass} object-cover`}
        />
      ) : (
        <div
          aria-hidden
          className={`${avatarClass} flex items-center justify-center bg-gradient-to-br from-orange-300 to-rose-400 text-4xl font-bold text-white`}
        >
          {name.charAt(0)}
        </div>
      )}
      <h1 className="mt-6 text-2xl font-bold tracking-tight">{name}</h1>
      <p className="mt-2 max-w-xs text-[15px] leading-relaxed text-muted">{bio}</p>
    </section>
  );
}
