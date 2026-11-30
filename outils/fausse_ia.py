# Fausse IA compatible OpenAI, pour l'essai : répond au fil de l'eau et note ce qu'elle a reçu.
import http.server, json, time
def lu(d):
    t = d if isinstance(d, str) else ' '.join(p.get('text', '') for p in d if isinstance(p, dict))
    n = 0 if isinstance(d, str) else sum(1 for p in d if isinstance(p, dict) and p.get('type') in ('image_url', 'image'))
    return ('titres' if 'Titres récents' in t else 'sans titres', len(t.splitlines()), 'lignes', n, 'images')
class H(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def do_POST(s):
        q = json.loads(s.rfile.read(int(s.headers['content-length']))); sy = q['messages'][0]['content']
        print('RECU', s.path, q['model'], 'fiche' if 'réponses courtes' in sy else 'sans fiche', 'portefeuille' if 'Portefeuille déclaré' in sy else 'sans portefeuille', 'cours' if '"prix"' in sy else 'sans cours', [m['role'] for m in q['messages']], *lu(q['messages'][-1]['content']), flush=True)
        s.send_response(200); s.send_header('content-type', 'text/event-stream'); s.send_header('connection', 'close'); s.end_headers()
        for m in ['<think>je réfléchis</think>', 'NVIDIA a clôturé ', 'à cent quarante-neuf dollars trente. ', 'Anthropic progresse légèrement. ', 'Le S&P 500 recule de 0,25 %. ', 'Aucune cause établie.']:
            s.wfile.write(('data: ' + json.dumps({'choices': [{'delta': {'content': m}}]}) + '\n\n').encode()); s.wfile.flush(); time.sleep(.35)
        s.wfile.write(b'data: [DONE]\n\n'); s.close_connection = True
    def log_message(s, *a): pass
http.server.ThreadingHTTPServer(('0.0.0.0', 8099), H).serve_forever()
