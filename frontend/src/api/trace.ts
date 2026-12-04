import request from '@/utils/request'

export const traceApi = {
  getMessageTrace: (messageId: number): Promise<unknown> => request.get(`/v2/chat/trace/${messageId}`),

  getCraftTrace: (craftId: string): Promise<unknown> => request.get(`/craft/${craftId}/trace`),
}
