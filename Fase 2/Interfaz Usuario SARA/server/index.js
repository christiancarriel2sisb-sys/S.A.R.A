const path = require('path');
require('dotenv').config({ path: path.join(__dirname, '../.env') });
const express = require('express');
const cors = require('cors');
const multer = require('multer');
const fs = require('fs');
const { SYSTEM_PROMPT, APOLOGY } = require('./sara-prompt');
const { validateChatRequest, validateAudioRequest } = require('./validate');

// Soporte para el nuevo SDK oficial @google/genai (compatible con claves 'AQ.')
// y fallback directo por cabecera x-goog-api-key hacia generativelanguage.googleapis.com
let GoogleGenAI = null;
try {
  ({ GoogleGenAI } = require('@google/genai'));
} catch (_) {
  // Si aún no se ejecutó npm install @google/genai, utiliza fetch nativo con cabecera x-goog-api-key
}

const app = express();
const PORT = process.env.PORT || 3000;

app.use(cors());
app.use(express.json());

const upload = multer({ dest: path.join(__dirname, 'uploads/') });
const SELECTED_MODEL = 'gemini-2.5-flash';

/**
 * Invoca la API de Gemini soportando tanto las nuevas claves "AQ..." como "AIza..."
 * mediante el nuevo SDK @google/genai o petición directa con cabecera `x-goog-api-key`.
 */
async function callGeminiWithModernAuth(apiKey, history, userMessage) {
  const cleanKey = (apiKey || '').trim().replace(/^["']|["']$/g, '');
  if (!cleanKey) {
    throw new Error('API Key de Gemini vacía');
  }

  // 1. Si el nuevo SDK @google/genai está instalado en node_modules, utilizarlo
  if (GoogleGenAI) {
    const ai = new GoogleGenAI({ apiKey: cleanKey });
    const contents = [];
    if (Array.isArray(history)) {
      for (const turn of history) {
        contents.push({
          role: turn.role === 'user' ? 'user' : 'model',
          parts: [{ text: turn.text }]
        });
      }
    }
    contents.push({
      role: 'user',
      parts: [{ text: userMessage || 'Hola' }]
    });

    const response = await ai.models.generateContent({
      model: SELECTED_MODEL,
      contents,
      config: {
        systemInstruction: SYSTEM_PROMPT
      }
    });
    return response.text ? response.text.trim() : APOLOGY;
  }

  // 2. Fallback nativo por cabecera oficial `x-goog-api-key` (compatible 100% con claves AQ. y AIza sin dependencias adicionales)
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${SELECTED_MODEL}:generateContent`;
  const contents = [];
  if (Array.isArray(history)) {
    for (const turn of history) {
      contents.push({
        role: turn.role === 'user' ? 'user' : 'model',
        parts: [{ text: turn.text }]
      });
    }
  }
  contents.push({
    role: 'user',
    parts: [{ text: userMessage || 'Hola' }]
  });

  const payload = {
    systemInstruction: {
      parts: [{ text: SYSTEM_PROMPT }]
    },
    contents
  };

  const res = await fetch(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'x-goog-api-key': cleanKey
    },
    body: JSON.stringify(payload)
  });

  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Error HTTP ${res.status} desde Google GenAI: ${errText}`);
  }

  const data = await res.json();
  const reply = data?.candidates?.[0]?.content?.parts?.map(p => p.text || '').join('') || '';
  return reply.trim() || APOLOGY;
}

// Health check endpoint
app.get('/api/health', (req, res) => {
  res.json({
    status: 'OK',
    message: 'SARA Backend Server (Fase 2 - Google GenAI AQ. Compatible) is running',
    timestamp: new Date().toISOString()
  });
});

// Gemini API Key Check
app.post('/api/gemini/check', async (req, res) => {
  const apiKey = req.headers['x-gemini-key'] || process.env.GEMINI_API_KEY;
  if (!apiKey) {
    return res.status(400).json({ success: false, error: 'API Key de Gemini no configurada en el servidor' });
  }

  const startTime = Date.now();
  try {
    await callGeminiWithModernAuth(apiKey, [], 'Ping test');
    const latency = Date.now() - startTime;
    res.json({ success: true, latency, model: SELECTED_MODEL, message: `Conexión exitosa con Gemini (${SELECTED_MODEL})` });
  } catch (err) {
    res.status(401).json({ success: false, error: err.message || 'API Key inválida o modelo no disponible' });
  }
});

// Gemini Chat Endpoint
app.post('/api/chat', async (req, res) => {
  const apiKey = req.headers['x-gemini-key'] || process.env.GEMINI_API_KEY;
  if (!apiKey) {
    return res.status(400).json({ success: false, error: 'API Key de Gemini no configurada' });
  }

  const { history, message } = req.body;
  if (!message && (!history || !Array.isArray(history))) {
    return res.status(400).json({ success: false, error: 'Mensaje o historial inválido' });
  }

  try {
    const replyText = await callGeminiWithModernAuth(apiKey, history, message);
    res.json({ success: true, reply: replyText });
  } catch (err) {
    console.error('Gemini Chat Error:', err);
    res.status(500).json({ success: false, error: err.message || APOLOGY });
  }
});

// OpenAI Whisper STT Endpoint
app.post('/api/whisper-stt', upload.single('audio'), async (req, res) => {
  const validation = validateAudioRequest(req);
  if (!validation.valid) {
    return res.status(400).json({ success: false, error: validation.error });
  }

  const audioFile = req.file;
  const openAiKey = process.env.OPENAI_API_KEY;

  try {
    if (openAiKey && audioFile) {
      const FormData = require('form-data');
      const fetch = require('node-fetch');
      const formData = new FormData();
      formData.append('file', fs.createReadStream(audioFile.path), {
        filename: audioFile.originalname || 'audio.webm',
        contentType: audioFile.mimetype || 'audio/webm'
      });
      formData.append('model', 'whisper-1');
      formData.append('language', 'es');

      const response = await fetch('https://api.openai.com/v1/audio/transcriptions', {
        method: 'POST',
        headers: {
          'Authorization': `Bearer ${openAiKey}`,
          ...formData.getHeaders()
        },
        body: formData
      });

      const data = await response.json();
      if (fs.existsSync(audioFile.path)) fs.unlinkSync(audioFile.path);

      if (!response.ok) {
        return res.status(response.status).json({ success: false, error: data.error?.message || 'Error en Whisper API' });
      }

      return res.json({ success: true, transcript: data.text });
    } else {
      if (audioFile && fs.existsSync(audioFile.path)) {
        fs.unlinkSync(audioFile.path);
      }
      return res.json({
        success: true,
        transcript: req.body?.fallbackText || '',
        mode: 'local-fallback'
      });
    }
  } catch (err) {
    if (audioFile && fs.existsSync(audioFile.path)) {
      fs.unlinkSync(audioFile.path);
    }
    return res.status(500).json({ success: false, error: err.message });
  }
});

// Serve Angular Static Build
const webDistPath = path.join(__dirname, '../web/dist/web/browser');
if (fs.existsSync(webDistPath)) {
  app.use(express.static(webDistPath));
  app.get('*', (req, res) => {
    res.sendFile(path.join(webDistPath, 'index.html'));
  });
}

app.listen(PORT, () => {
  console.log(`=================================================`);
  console.log(`🤖 SARA Server running on http://localhost:${PORT}`);
  console.log(`🔑 Gemini Key Configured: ${process.env.GEMINI_API_KEY ? 'YES' : 'NO'}`);
  console.log(`=================================================`);
});
