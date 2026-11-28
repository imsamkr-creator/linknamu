export type LinkItem = {
  id: string;
  title: string;
  url: string;
};

export type ProfileData = {
  name: string;
  bio: string;
  /** public/ 폴더 기준 경로 또는 외부 이미지 URL. 비워 두면 이름 첫 글자로 대체됩니다. */
  imageUrl?: string;
  links: LinkItem[];
};

// TODO: 보여 주기용 더미 값입니다. 실제 내 정보와 링크로 바꿔 주세요.
export const profile: ProfileData = {
  name: "박기락",
  bio: "풀스택 개발자 | 요즘에는 AI 개발에 관심이 많아요",
  imageUrl: "/profile.jpg",
  links: [
    { id: "github", title: "GitHub", url: "https://github.com" },
    { id: "singa-ms", title: "🏫 신가중학교", url: "https://singa.jge.ms.kr/main/main.php" },
    { id: "email", title: "메일 보내기", url: "mailto:imsam.kr@gmail.com" },
  ],
};
