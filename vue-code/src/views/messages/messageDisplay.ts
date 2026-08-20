export const displayBuyerName = (buyerUserName?: string | null): string => {
  return buyerUserName?.trim() ? buyerUserName : '系统消息'
}
