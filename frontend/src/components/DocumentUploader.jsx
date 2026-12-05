import { useCallback, useEffect, useState } from 'react'
import api from '../api/axiosInstance'

const MAX_BYTES = 10 * 1024 * 1024 // 10 MB
const ALLOWED_TYPES = ['application/pdf', 'image/png', 'image/jpeg']

const UPLOAD_ENDPOINTS = {
  CALIBRATION_CERTIFICATE: (id) => `/api/storage/calibration/${id}/certificate`,
  EQUIPMENT_MANUAL: (id) => `/api/storage/equipment/${id}/manual`,
  MAINTENANCE_REPORT: (id) => `/api/storage/work-orders/${id}/report`,
}

function formatBytes(bytes) {
  if (!bytes) return '0 B'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function formatDateTime(value) {
  if (!value) return '—'
  const d = new Date(value)
  return Number.isNaN(d.getTime()) ? value : d.toLocaleString()
}

export default function DocumentUploader({
  entityType,
  entityId,
  canUpload = false,
  canDelete = false,
  title = 'Documents',
}) {
  const [documents, setDocuments] = useState([])
  const [loading, setLoading] = useState(false)
  const [uploading, setUploading] = useState(false)
  const [progress, setProgress] = useState(0)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  const loadDocuments = useCallback(async () => {
    if (!entityType || !entityId) return
    setLoading(true)
    try {
      const res = await api.get('/api/storage/documents', { params: { entityType, entityId } })
      setDocuments(Array.isArray(res.data) ? res.data : [])
    } catch {
      setDocuments([])
    } finally {
      setLoading(false)
    }
  }, [entityType, entityId])

  useEffect(() => {
    loadDocuments()
  }, [loadDocuments])

  async function handleFileChange(e) {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return

    setError('')
    setSuccess('')

    if (!ALLOWED_TYPES.includes(file.type)) {
      setError('Unsupported file type. Please select a PDF, PNG, or JPEG file.')
      return
    }
    if (file.size > MAX_BYTES) {
      setError('File exceeds the 10 MB maximum size limit.')
      return
    }

    const endpointBuilder = UPLOAD_ENDPOINTS[entityType]
    if (!endpointBuilder) {
      setError(`Unsupported document type: ${entityType}`)
      return
    }

    const formData = new FormData()
    formData.append('file', file)

    setUploading(true)
    setProgress(0)
    try {
      await api.post(endpointBuilder(entityId), formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
        onUploadProgress: (evt) => {
          if (evt.total) {
            setProgress(Math.round((evt.loaded * 100) / evt.total))
          }
        },
      })
      setSuccess(`Uploaded "${file.name}" successfully.`)
      await loadDocuments()
    } catch (err) {
      setError(err?.response?.data?.message || err?.response?.data?.error || err?.message || 'Upload failed.')
    } finally {
      setUploading(false)
      setProgress(0)
    }
  }

  async function handleView(docId) {
    setError('')
    try {
      const res = await api.get(`/api/storage/documents/${docId}/link`)
      const relativeUrl = res.data?.url
      if (!relativeUrl) throw new Error('Signed link was not returned.')
      const base = api.defaults.baseURL || 'http://localhost:8080'
      const fullUrl = relativeUrl.startsWith('http') ? relativeUrl : `${base}${relativeUrl}`
      window.open(fullUrl, '_blank', 'noopener,noreferrer')
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to generate temporary view link.')
    }
  }

  async function handleDelete(docId) {
    setError('')
    setSuccess('')
    try {
      await api.delete(`/api/storage/documents/${docId}`)
      setSuccess('Document deleted.')
      await loadDocuments()
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Unable to delete document.')
    }
  }

  if (!entityId) return null

  return (
    <div className="booking-form-card" style={{ marginTop: '0.75rem' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
        <h3 style={{ margin: 0 }}>{title}</h3>
        {canUpload && (
          <label className="mw-btn-sm mw-btn-primary" style={{ cursor: uploading ? 'wait' : 'pointer' }}>
            {uploading ? `Uploading ${progress}%…` : 'Upload PDF / PNG / JPEG'}
            <input
              type="file"
              accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg"
              style={{ display: 'none' }}
              disabled={uploading}
              onChange={handleFileChange}
            />
          </label>
        )}
      </div>
      <small style={{ color: '#64748b' }}>Max 10 MB • PDF, PNG, or JPEG • Private 10-minute links</small>

      {uploading && (
        <div style={{ background: '#e2e8f0', borderRadius: '999px', height: '6px', overflow: 'hidden' }}>
          <div style={{ width: `${progress}%`, background: '#2563eb', height: '100%' }} />
        </div>
      )}
      {success && <div className="mw-notice" role="status">{success}</div>}
      {error && <div className="module-alert" role="alert">{error}</div>}

      {loading ? (
        <p role="status">Loading documents…</p>
      ) : documents.length === 0 ? (
        <p style={{ margin: '0.25rem 0 0', color: '#64748b' }}>No documents uploaded yet.</p>
      ) : (
        <ul style={{ listStyle: 'none', padding: 0, margin: '0.5rem 0 0', display: 'flex', flexDirection: 'column', gap: '0.45rem' }}>
          {documents.map((doc) => (
            <li
              key={doc.id}
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: '0.75rem',
                padding: '0.5rem 0.65rem',
                background: '#f8fafc',
                borderRadius: '6px',
                border: '1px solid #e2e8f0',
                flexWrap: 'wrap',
              }}
            >
              <div>
                <div><strong>{doc.originalFilename}</strong> ({formatBytes(doc.fileSizeBytes)})</div>
                <small style={{ color: '#64748b' }}>
                  Uploaded {formatDateTime(doc.uploadedAt)}{doc.uploadedByName ? ` by ${doc.uploadedByName}` : ''}
                </small>
              </div>
              <div className="mw-actions">
                <button type="button" className="mw-btn-sm mw-btn-primary" onClick={() => handleView(doc.id)}>
                  View (10m link)
                </button>
                {canDelete && (
                  <button type="button" className="mw-btn-sm mw-btn-danger" onClick={() => handleDelete(doc.id)}>
                    Delete
                  </button>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
