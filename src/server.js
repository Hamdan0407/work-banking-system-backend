import express from 'express';

export const app = express();
app.use(express.json());
app.get('/health', (_request, response) => response.json({ status: 'ok' }));

if (process.env.NODE_ENV !== 'test') {
  const port = process.env.PORT || 3000;
  app.listen(port, () => console.log(`API listening on ${port}`));
}