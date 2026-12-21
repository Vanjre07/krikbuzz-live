import axios from "axios";
export const api = axios.create({ baseURL: "/api", timeout: 12000 });
api.interceptors.request.use((config) => {
  const token = localStorage.getItem("krikbuzz-token");
  if (token) config.headers.Authorization = "Bearer " + token;
  return config;
});
api.interceptors.response.use(
  (r) => r.data,
  (error) => {
    if (
      error.response?.status === 401 &&
      localStorage.getItem("krikbuzz-token")
    ) {
      localStorage.removeItem("krikbuzz-token");
      localStorage.removeItem("krikbuzz-user");
      window.dispatchEvent(new Event("auth-expired"));
    }
    return Promise.reject(error);
  },
);
export const failure = (e) =>
  e.response?.data?.error || e.message || "Something went wrong";
export const match = (path = "") => api.get("/matches/demo" + path);
