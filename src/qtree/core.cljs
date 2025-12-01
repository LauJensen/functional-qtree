(ns qtree.core
  (:require
   [clojure.walk :as w]))

;; Minimum cell size
(def _Q_MINIMUM_SIZE 50)

;; CANVAS UTILS

(defn resize-canvas!
  " Ensures each pixel on the canvas corresponds to
    a single on-screen pixel "
  [ canvas ]
  (let [rect (.getBoundingClientRect canvas)
        dpr  (or js/window.devicePixelRatio 1)
        w    (* (.-width rect)  dpr)
        h    (* (.-height rect) dpr)]
    (when (or (not= (.-width canvas) w)
              (not= (.-height canvas) h))
      (set! (.-width canvas) w)
      (set! (.-height canvas) h))))

(defn draw
  " Draws a single rectangle from tree/:bounds.

    clear? optionally wipes the canvas before drawcall "
  [ clear? canvas ctx tree color ]
  (let [[x1 y1 x2 y2] (:bounds tree)
        w      (.-width canvas)
        h      (.-height canvas)
        rw     (- x2 x1)
        rh     (- y2 y1)]
    (when clear?
       (.clearRect ctx 0 0 w h))
    (set! (.-lineWidth ctx) 1)
    (set! (.-strokeStyle ctx) color)
    (.strokeRect ctx x1 y1 rw rh)))

(defn hash-str
  " Standard 32bit hash: [..].map((% << 5) - h + ch(idx) "
  [ s ]
  (reduce #(-> (bit-shift-left %1 5)
               (- %1)
               (+ (.charCodeAt %2 0))
               (bit-or 0))
          0 s))

(defn get-tree-color
  [ {c :center} ]
  (let [hash (bit-and (hash-str (str c)) 0xffffff)
        hex  (.toString hash 16)]
    (str "#" (apply str (repeat (- 6 (count hex)) "0")) hex)))

(defn draw-all
  " Draws an entire tree "
  [ canvas ctx tree ]
  (draw (:root? tree)
        canvas ctx
        tree
        (get-tree-color tree))
  (when-let [children (:children tree)]
    (doseq [c children]
      (draw-all canvas ctx c))))

;; QUAD TREE

(defn half
  " Halfway point between c2 and c1 "
  [c2 c1]
  (+ c1 (/ (- c2 c1) 2)))

(defn qtree
  " Instantiates a tree node "
  [[x1 y1 x2 y2]]
  {:root?   false
   :bounds  [x1 y1 x2 y2]
   :center  (mapv #(js/Math.floor %)
                  [(half x2 x1)
                   (half y2 y1)])
   :width   (- x2 x1)})

(defn subdivide
  " Attaches 4 :children to the node "
  [ {:keys [bounds] :as node} ]
  (let [[x1 y1 x2 y2] bounds
        top-left      [x1           y1           (half x2 x1) (half y2 y1)]
        top-right     [(half x2 x1) y1           x2           (half y2 y1)]
        bottom-left   [x1           (half y2 y1) (half x2 x1) y2]
        bottom-right  [(half x2 x1) (half y2 y1) x2           y2]]
    (->> (mapv qtree [top-left    top-right
                      bottom-left bottom-right])
         (assoc node :children))))

(defn distance
  [[x1 y1] [x2 y2]]
  (js/Math.sqrt
   (+ (js/Math.pow (- x2 x1) 2)
      (js/Math.pow (- y2 y1) 2))))

(defn too-close?
  " Determines if the camera is closer than halfway to
    the edge of a node "
  [ node camera ]
  (< (distance camera (:center node))
     (:width node)))

(defn split?
  [ node camera ]
  (and (too-close? node camera)
       (> (:width node) _Q_MINIMUM_SIZE)))

(defn camera-move-event
  [ canvas ctx e ]
  (let [rect   (.getBoundingClientRect canvas)
        dpr    (or js/window.devicePixelRatio 1)
        x      (* (- (.-clientX e) (.-left rect)) dpr)
        y      (* (- (.-clientY e) (.-top rect))  dpr)]
    (->>
     (w/prewalk
      (fn [n]
        (if (and (map? n) (split? n [x y]))
          (subdivide n)
          n))
      (-> (qtree [0 0 (.-width canvas) (.-height canvas)])
          (assoc :root? true)))
     (draw-all canvas ctx))))

(defn main
  [ canvas-id ]
  (let [canvas  (.getElementById js/document canvas-id)
        updater (partial camera-move-event
                         canvas
                         (.getContext canvas "2d"))]
    (resize-canvas! canvas)
    (.addEventListener canvas "mousemove" updater)
    ;; ↓↓ This is to give mobile readers a chance
    (.addEventListener canvas "click"     updater)))

(.addEventListener js/window "load"
                   (fn [] (main "quadtree")))
