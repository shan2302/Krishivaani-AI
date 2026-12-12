import { createContext, useContext } from 'react';

export const ChatActionsContext = createContext({
  onEvaluate: null,
});

export function useChatActions() {
  return useContext(ChatActionsContext);
}
