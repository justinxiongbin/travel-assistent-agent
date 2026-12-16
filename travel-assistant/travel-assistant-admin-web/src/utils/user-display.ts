interface DisplayAccount {
  nickname?: string | null;
  username?: string | null;
}

const graphemes = typeof Intl.Segmenter === "function" ? new Intl.Segmenter() : undefined;

export function getUserDisplayIdentity({ nickname, username }: DisplayAccount) {
  const account = username?.trim() || "";
  const label = nickname?.trim() || account;
  const initial =
    graphemes?.segment(label)[Symbol.iterator]().next().value?.segment ||
    Array.from(label)[0] ||
    "?";
  return { label, account, initial };
}
