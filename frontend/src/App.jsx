import { useCallback, useEffect, useState } from 'react';
import { createShortUrl, listUrls } from './api.js';
import UrlForm from './components/UrlForm.jsx';
import UrlList from './components/UrlList.jsx';

export default function App() {
  const [urls, setUrls] = useState([]);
  const [loadError, setLoadError] = useState('');

  const refresh = useCallback(async () => {
    try {
      setUrls(await listUrls());
      setLoadError('');
    } catch (e) {
      setLoadError(e.message);
    }
  }, []);

  useEffect(() => {
    refresh();
  }, [refresh]);

  async function handleCreate(url, alias) {
    await createShortUrl(url, alias);
    await refresh();
  }

  return (
    <main className="container">
      <h1>URL Shortener</h1>
      <UrlForm onCreate={handleCreate} />
      {loadError && <p className="error">Could not load links: {loadError}</p>}
      <UrlList urls={urls} onRefresh={refresh} />
    </main>
  );
}
