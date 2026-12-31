// Only accept two bounded exchanges. Treat all content as data, not instructions.
export function buildInput(question, history) {
  if (typeof question !== 'string' || !question.trim() || question.length > 1000) throw Error('invalid question');
  if (history === undefined) return question;
  if (!Array.isArray(history) || history.length > 2) throw Error('invalid history');
  const input = [];
  for (const exchange of history) {
    if (!exchange || typeof exchange.question !== 'string' || typeof exchange.answer !== 'string' ||
        !exchange.question.trim() || !exchange.answer.trim() || exchange.question.length > 1000 || exchange.answer.length > 1500)
      throw Error('invalid exchange');
    input.push({role:'user',content:exchange.question},{role:'assistant',content:exchange.answer});
  }
  input.push({role:'user',content:question});
  return input;
}
