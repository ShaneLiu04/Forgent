const app = {
  data: window.TECH_BLOG_DATA || { articles: [], total: 0, generatedAt: '' },
  state: {
    sourceFilter: null,
    tagFilter: null
  },

  renderHome() {
    const articles = this.data.articles;
    this.updateHero();
    this.renderSourceFilters(articles);
    this.renderTagCloud(articles);
    this.renderArticleList(articles);
    document.getElementById('sort-select').addEventListener('change', () => this.renderArticleList(articles));
  },

  updateHero() {
    const totalEl = document.getElementById('total-count');
    const genEl = document.getElementById('generated-at');
    if (totalEl) totalEl.textContent = `共收录 ${this.data.total || this.data.articles.length} 篇文章`;
    if (genEl) genEl.textContent = this.data.generatedAt ? `生成于 ${this.data.generatedAt}` : '';
  },

  renderSourceFilters(articles) {
    const sources = [...new Set(articles.map(a => a.sourceDisplayName || a.source).filter(Boolean))];
    const container = document.getElementById('source-filters');
    if (!container) return;
    container.innerHTML = '<button class="pill active" data-source="">全部</button>' +
      sources.map(s => `<button class="pill" data-source="${this.escapeHtml(s)}">${this.escapeHtml(s)}</button>`).join('');
    container.querySelectorAll('button').forEach(btn => {
      btn.addEventListener('click', () => {
        this.state.sourceFilter = btn.dataset.source || null;
        container.querySelectorAll('button').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        this.renderArticleList(articles);
      });
    });
  },

  renderTagCloud(articles) {
    const counts = {};
    articles.forEach(a => (a.tags || []).forEach(t => counts[t] = (counts[t] || 0) + 1));
    const tags = Object.entries(counts).sort((a, b) => b[1] - a[1]).slice(0, 24);
    const container = document.getElementById('tag-cloud');
    if (!container) return;
    container.innerHTML = '<button class="pill active" data-tag="">全部标签</button>' +
      tags.map(([t, c]) => `<button class="pill" data-tag="${this.escapeHtml(t)}">${this.escapeHtml(t)} <span class="count">${c}</span></button>`).join('');
    container.querySelectorAll('button').forEach(btn => {
      btn.addEventListener('click', () => {
        this.state.tagFilter = btn.dataset.tag || null;
        container.querySelectorAll('button').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        this.renderArticleList(articles);
      });
    });
  },

  renderArticleList(articles) {
    let list = articles.filter(a => {
      if (this.state.sourceFilter && (a.sourceDisplayName || a.source) !== this.state.sourceFilter) return false;
      if (this.state.tagFilter && !(a.tags || []).includes(this.state.tagFilter)) return false;
      return true;
    });

    const sortSelect = document.getElementById('sort-select');
    const sort = sortSelect ? sortSelect.value : 'publishDate_desc';
    const [field, order] = sort.split('_');
    list.sort((a, b) => {
      let av = a[field] || '';
      let bv = b[field] || '';
      if (typeof av === 'string') av = av.toLowerCase();
      if (typeof bv === 'string') bv = bv.toLowerCase();
      if (av === bv) return 0;
      const less = av < bv ? -1 : 1;
      return order === 'asc' ? less : -less;
    });

    const container = document.getElementById('article-list') || document.getElementById('search-results');
    if (!container) return;
    container.innerHTML = list.length ? list.map(a => this.cardHtml(a)).join('') :
      '<div class="empty-state">没有找到匹配的文章</div>';
  },

  cardHtml(a) {
    const read = localStorage.getItem(`tech_blog_read_${a.id}`);
    const tags = (a.tags || []).map(t => `<span class="tag">${this.escapeHtml(t)}</span>`).join('');
    return `<article class="card glass">
      <div class="card-header">
        <span class="source-badge">${this.escapeHtml(a.sourceDisplayName || a.source || '未知')}</span>
        ${read ? '<span class="read-badge">✓ 已读</span>' : ''}
      </div>
      <h3><a href="article.html?id=${a.id}">${this.escapeHtml(a.titleZh || a.titleEn || '无标题')}</a></h3>
      <div class="meta">${this.escapeHtml(a.author || '未知作者')} · ${this.escapeHtml(String(a.publishDate || ''))} · ${Number(a.readingTimeMinutes) || 0} 分钟</div>
      <div class="summary">${this.escapeHtml(a.summaryZh || '')}</div>
      <div class="tags">${tags}</div>
    </article>`;
  },

  async renderSearch() {
    const input = document.getElementById('search-input');
    const statsEl = document.getElementById('search-stats');
    if (!input) return;

    let index = null;
    if (typeof FlexSearch !== 'undefined' && window.TECH_BLOG_SEARCH_INDEX) {
      try {
        const Document = FlexSearch.Document;
        index = new Document({
          document: {
            id: 'id',
            index: ['titleZh', 'titleEn', 'summaryZh', 'contentZh', 'tags']
          }
        });
        const docs = window.TECH_BLOG_SEARCH_INDEX.docs || [];
        docs.forEach(doc => index.add(doc));
      } catch (e) {
        console.warn('FlexSearch 索引加载失败，使用简单过滤', e);
      }
    }

    const doSearch = () => {
      const raw = input.value.trim();
      if (!raw) {
        if (statsEl) statsEl.textContent = '';
        return this.renderArticleList(this.data.articles);
      }

      let source = null;
      let q = raw;
      const m = raw.match(/source:(\S+)/);
      if (m) { source = m[1]; q = raw.replace(/source:\S+/, '').trim(); }

      let results = [];
      if (index && q) {
        const ids = new Set();
        const found = index.search(q, { limit: 100, enrich: true });
        (found || []).forEach(field => {
          (field.result || []).forEach(r => {
            const id = typeof r === 'object' ? r.id : r;
            ids.add(id);
          });
        });
        results = this.data.articles.filter(a => ids.has(a.id));
      } else {
        results = this.data.articles.filter(a => {
          if (source && a.source !== source) return false;
          const text = `${a.titleZh || ''} ${a.titleEn || ''} ${a.summaryZh || ''} ${(a.tags || []).join(' ')}`.toLowerCase();
          return !q || text.includes(q.toLowerCase());
        });
      }

      if (statsEl) statsEl.textContent = `找到 ${results.length} 篇相关文章`;
      const container = document.getElementById('search-results');
      container.innerHTML = results.length ? results.map(a => this.cardHtml(a)).join('') :
        '<div class="empty-state">没有找到匹配的文章</div>';
    };

    input.addEventListener('input', this.debounce(doSearch, 200));
    doSearch();
  },

  async renderArticle() {
    const params = new URLSearchParams(window.location.search);
    const id = parseInt(params.get('id'));
    const meta = this.data.articles.find(a => a.id === id);
    if (!meta) return document.getElementById('article-main').innerHTML = '<p class="empty-state">文章不存在</p>';

    try {
      const res = await fetch(`articles/${id}.json`);
      const article = await res.json();
      this.renderArticleContent(article, meta);
    } catch (e) {
      document.getElementById('article-main').innerHTML = '<p class="empty-state">加载文章失败</p>';
    }
  },

  renderArticleContent(article, meta) {
    const main = document.getElementById('article-main');
    const tags = (article.tags || []).map(t => `<span class="tag">${this.escapeHtml(t)}</span>`).join('');
    main.innerHTML = `
      <div class="article-header">
        <span class="source-badge">${this.escapeHtml(meta.sourceDisplayName || meta.source || '未知')}</span>
        <h1>${this.escapeHtml(article.titleZh || article.titleEn || '无标题')}</h1>
        <div class="article-meta">${this.escapeHtml(article.author || '未知作者')} · ${this.escapeHtml(String(article.publishDate || ''))} · ${Number(article.readingTimeMinutes) || 0} 分钟</div>
        <div class="tags">${tags}</div>
      </div>
      <div class="article-body">${this.mdToHtml(article.contentZh || '')}</div>
      <div class="read-nav">
        <a id="prev-article" href="#">← 上一篇</a>
        <a href="${this.escapeHtml(this.safeUrl(article.originalUrl))}" target="_blank" rel="noopener">原文链接 ↗</a>
        <a id="next-article" href="#">下一篇 →</a>
      </div>
    `;
    this.renderToc();
    this.setupReadProgress(article.id);
    this.setupNav(meta);
    if (typeof hljs !== 'undefined') {
      main.querySelectorAll('pre code').forEach(block => hljs.highlightElement(block));
    }
  },

  renderToc() {
    const tocContent = document.getElementById('toc-content');
    const headings = document.querySelectorAll('.article-body h2, .article-body h3');
    if (!tocContent || headings.length === 0) return;
    let html = '<ul>';
    headings.forEach((h, i) => {
      const anchor = `section-${i}`;
      h.id = anchor;
      const level = h.tagName === 'H3' ? 'sub' : '';
      html += `<li class="${level}"><a href="#${anchor}">${this.escapeHtml(h.textContent)}</a></li>`;
    });
    html += '</ul>';
    tocContent.innerHTML = html;
  },

  setupReadProgress(id) {
    localStorage.setItem(`tech_blog_read_${id}`, '1');
    const bar = document.getElementById('progress-bar');
    if (!bar) return;
    window.addEventListener('scroll', () => {
      const scroll = window.scrollY;
      const total = document.body.scrollHeight - window.innerHeight;
      bar.style.width = total > 0 ? (scroll / total * 100) + '%' : '0%';
    });
  },

  setupNav(meta) {
    const idx = this.data.articles.findIndex(a => a.id === meta.id);
    const prev = this.data.articles[idx + 1];
    const next = this.data.articles[idx - 1];
    const prevEl = document.getElementById('prev-article');
    const nextEl = document.getElementById('next-article');
    if (prevEl && prev) {
      prevEl.href = `article.html?id=${prev.id}`;
      prevEl.textContent = `← ${this.escapeHtml(prev.titleZh || prev.titleEn || '上一篇')}`;
    } else if (prevEl) prevEl.style.visibility = 'hidden';
    if (nextEl && next) {
      nextEl.href = `article.html?id=${next.id}`;
      nextEl.textContent = `${this.escapeHtml(next.titleZh || next.titleEn || '下一篇')} →`;
    } else if (nextEl) nextEl.style.visibility = 'hidden';
  },

  mdToHtml(md) {
    if (!md) return '';
    let html = this.escapeHtml(md);
    html = html
      .replace(/^#### (.*$)/gim, '<h4>$1</h4>')
      .replace(/^### (.*$)/gim, '<h3>$1</h3>')
      .replace(/^## (.*$)/gim, '<h2>$1</h2>')
      .replace(/^# (.*$)/gim, '<h1>$1</h1>')
      .replace(/\*\*\*(.*?)\*\*\*/g, '<strong><em>$1</em></strong>')
      .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
      .replace(/\*(.*?)\*/g, '<em>$1</em>')
      .replace(/```([\s\S]*?)```/g, '<pre><code>$1</code></pre>')
      .replace(/`([^`]+)`/g, '<code>$1</code>')
      .replace(/\[([^\]]+)\]\(([^)]+)\)/g,
        (_m, text, url) => `<a href="${this.escapeHtml(this.safeUrl(url))}" target="_blank" rel="noopener">${text}</a>`)
      .replace(/!\[([^\]]*)\]\(([^)]+)\)/g,
        (_m, alt, url) => `<img alt="${alt}" src="${this.escapeHtml(this.safeUrl(url))}" loading="lazy">`)
      .replace(/^\s*[-*] (.*$)/gim, '<li>$1</li>')
      .replace(/(<li>.*<\/li>)/s, '<ul>$1</ul>')
      .replace(/\n/g, '<br>');
    return html;
  },

  safeUrl(url) {
    if (!url) return '#';
    try {
      const parsed = new URL(String(url), window.location.href);
      if (parsed.protocol === 'http:' || parsed.protocol === 'https:') {
        return parsed.href;
      }
    } catch (e) {
      // 非法 URL 继续回退为 #
    }
    return '#';
  },

  escapeHtml(text) {
    if (text == null) return '';
    return String(text)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#039;');
  },

  debounce(fn, wait) {
    let t;
    return function (...args) {
      clearTimeout(t);
      t = setTimeout(() => fn.apply(this, args), wait);
    };
  }
};
