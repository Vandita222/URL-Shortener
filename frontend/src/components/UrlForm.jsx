import { useState } from 'react';

export default function UrlForm({ onCreate }) {
  const [url, setUrl] = useState('');
  const [alias, setAlias] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      await onCreate(url, alias);
      setUrl('');
      setAlias('');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} className="card">
      <label>
        Long URL
        <input
          type="text"
          placeholder="https://example.com/very/long/path"
          value={url}
          onChange={(e) => setUrl(e.target.value)}
          required
        />
      </label>
      <label>
        Custom alias (optional)
        <input
          type="text"
          placeholder="my-link"
          value={alias}
          onChange={(e) => setAlias(e.target.value)}
        />
      </label>
      <button type="submit" disabled={busy}>
        {busy ? 'Shortening...' : 'Shorten'}
      </button>
      {error && <p className="error">{error}</p>}
    </form>
  );
}
