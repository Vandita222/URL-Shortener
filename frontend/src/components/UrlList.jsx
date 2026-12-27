import { useState } from 'react';

export default function UrlList({ urls, onRefresh }) {
  const [copied, setCopied] = useState('');

  async function copy(text, code) {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(code);
      setTimeout(() => setCopied(''), 1500);
    } catch {
      window.prompt('Copy this link:', text);
    }
  }

  return (
    <section className="card">
      <div className="row">
        <h2>Your links</h2>
        <button type="button" className="secondary" onClick={onRefresh}>
          Refresh clicks
        </button>
      </div>
      {urls.length === 0 ? (
        <p className="muted">No links yet.</p>
      ) : (
        <ul className="list">
          {urls.map((u) => (
            <li key={u.shortCode}>
              <div>
                <a href={u.shortUrl} target="_blank" rel="noreferrer">
                  {u.shortUrl}
                </a>
                <div className="muted small">{u.originalUrl}</div>
              </div>
              <div className="actions">
                <span className="badge">{u.clickCount} clicks</span>
                <button type="button" className="secondary" onClick={() => copy(u.shortUrl, u.shortCode)}>
                  {copied === u.shortCode ? 'Copied' : 'Copy'}
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
