(() => {
  const meta = name => document.querySelector(`meta[name="${name}"]`)?.content;
  const ctx = (meta('ctx') || '/').replace(/;.*$/, '').replace(/\/$/, '');
  const url = path => (path && path.startsWith('/') ? ctx + path : path);

  // Nút yêu thích / theo dõi (AJAX, kèm CSRF token)
  document.querySelectorAll('[data-toggle-url]').forEach(btn => btn.addEventListener('click', async () => {
    btn.disabled = true;
    try {
      const res = await fetch(btn.dataset.toggleUrl, { method: 'POST', headers: { [meta('_csrf_header')]: meta('_csrf') } });
      if (!res.ok) throw new Error();
      btn.classList.toggle('active', (await res.json()).active);
    } catch {
      alert('Không thực hiện được, vui lòng tải lại trang.');
    } finally {
      btn.disabled = false;
    }
  }));

  document.querySelectorAll('form[data-confirm]').forEach(f =>
    f.addEventListener('submit', e => { if (!confirm(f.dataset.confirm)) e.preventDefault(); }));

  document.querySelectorAll('[data-count]').forEach(area => area.addEventListener('input', () =>
    document.getElementById(area.dataset.count).textContent = area.value.trim().length));

  document.querySelectorAll('input[type=file]').forEach(input => input.addEventListener('change', () => {
    const files = [...input.files];
    const tooBig = files.some(f => f.size > (f.type.startsWith('video/') ? 20 : 5) * 1024 * 1024);
    if (tooBig || (input.dataset.maxFiles && files.length > Number(input.dataset.maxFiles))) {
      alert('Ảnh tối đa 5MB, video tối đa 20MB, tối đa 5 file.');
      input.value = '';
    }
  }));

  // Top 20: tab + lazy loading
  const grid = document.getElementById('topGrid');
  if (!grid) return;
  const more = document.getElementById('topMore');
  let type = 'newest', page = 0, request = 0;
  const el = (tag, cls, text) => {
    const node = document.createElement(tag);
    node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  };
  const card = p => {
    const col = el('div', 'col');
    const link = el('a', 'card product-card h-100 text-decoration-none text-reset');
    link.href = url('/products/' + p.id);
    const img = el('img', 'card-img-top');
    img.src = url(p.image);
    img.alt = p.name;
    const body = el('div', 'card-body');
    body.append(el('div', 'small text-muted', p.store), el('h3', 'h6 card-title', p.name),
      el('div', 'price', Number(p.price).toLocaleString('vi-VN') + ' ₫'),
      el('div', 'small', `★ ${p.rating.toFixed(1)} (${p.ratingCount}) · Đã bán ${p.sold}`));
    link.append(img, body);
    col.append(link);
    return col;
  };
  async function load(reset) {
    const current = ++request;
    if (reset) { page = 0; grid.replaceChildren(); }
    more.classList.add('d-none');
    const res = await fetch(url(`/api/user/products/top?type=${type}&page=${page}`));
    if (!res.ok || current !== request) return;
    const data = await res.json();
    if (current !== request) return;
    grid.append(...data.items.map(card));
    page++;
    more.classList.toggle('d-none', page >= data.totalPages);
  }
  document.querySelectorAll('[data-top]').forEach(tab => tab.addEventListener('click', () => {
    document.querySelectorAll('[data-top]').forEach(t => t.classList.toggle('active', t === tab));
    type = tab.dataset.top;
    load(true);
  }));
  more.addEventListener('click', () => load(false));
  load(true);
})();
